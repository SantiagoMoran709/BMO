"""Arranca el puente privado y conecta un teléfono autorizado por USB."""
import argparse
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import time
import urllib.request

ROOT = Path(__file__).resolve().parent
PRIVATE = Path(os.environ['LOCALAPPDATA']) / 'BMO' / 'private'
ADB = Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk/platform-tools/adb.exe'
PACKAGE = 'local.bmo.companion'

def adb(*args, data=None):
    return subprocess.run([str(ADB), *args], input=data, capture_output=True, check=True,env=dict(os.environ,ADB_USB_LEGACY='1')).stdout

def health(token):
    request = urllib.request.Request('http://127.0.0.1:8765/health',
                                    headers={'Authorization': 'Bearer ' + token})
    try:
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request, timeout=2) as r:
            return json.load(r).get('model') == 'bmo'
    except OSError:
        return False

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--install', action='store_true', help='Instala o actualiza el APK de desarrollo.')
    parser.add_argument('--server-only', action='store_true', help='Inicia solo el puente para mantenimiento.')
    args = parser.parse_args()
    devices = [line.split()[0] for line in adb('devices').decode().splitlines()[1:]
               if len(line.split()) >= 2 and line.split()[1] == 'device']
    if not args.server_only and len(devices) != 1:
        raise RuntimeError('Conecta exactamente un teléfono y autoriza la depuración USB.')
    if args.install:
        apk = ROOT / 'android/app/build/outputs/apk/debug/app-debug.apk'
        if not apk.exists():
            raise RuntimeError('Primero debes compilar el APK; consulta README.md.')
        print(adb('install', '-r', str(apk)).decode().strip(), flush=True)
    if not args.server_only and not adb('shell', 'pm', 'path', PACKAGE).strip():
        raise RuntimeError('BMO no está instalado. Ejecuta de nuevo con --install.')
    PRIVATE.mkdir(parents=True, exist_ok=True)
    config_path = PRIVATE / 'connection.json'
    if config_path.exists():
        config = json.loads(config_path.read_text(encoding='utf-8'))
    else:
        config = {'endpoint': 'http://127.0.0.1:8765', 'token': secrets.token_urlsafe(48)}
        config_path.write_text(json.dumps(config), encoding='utf-8')
    if not health(config['token']):
        log = open(PRIVATE / 'server.log', 'ab')
        gpu_python = Path(os.environ['LOCALAPPDATA']) / 'BMO/voice-gpu-env/Scripts/python.exe'
        voice_python = gpu_python if gpu_python.exists() else Path(os.environ['LOCALAPPDATA']) / 'BMO/voice-env/Scripts/python.exe'
        bridge_python = str(voice_python) if voice_python.exists() else sys.executable
        process = subprocess.Popen([bridge_python, str(ROOT / 'server/bmo_server.py'),
                                    '--config', str(config_path)], stdin=subprocess.DEVNULL,
                                   stdout=log, stderr=log, creationflags=subprocess.CREATE_NO_WINDOW)
        log.close()
        (PRIVATE / 'server.pid').write_text(str(process.pid), encoding='ascii')
        for _ in range(30):
            if health(config['token']):
                break
            if process.poll() is not None:
                raise RuntimeError('No pude iniciar el puente. Revisa si el puerto 8765 está ocupado.')
            time.sleep(.2)
        else:
            raise RuntimeError('El puente no respondió al iniciar.')
    if args.server_only:
        print('Puente BMO iniciado.', flush=True)
        return
    gpu_python = Path(os.environ['LOCALAPPDATA']) / 'BMO/voice-gpu-env/Scripts/python.exe'
    if gpu_python.exists():
        print('Preparando la voz local; el primer inicio tarda más...', flush=True)
        req=urllib.request.Request('http://127.0.0.1:8765/warmup',data=b'{}',
                                    headers={'Authorization':'Bearer '+config['token'],'Content-Type':'application/json'})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(req,timeout=180) as response:
            result=json.load(response)
        if not result.get('ready'):
            raise RuntimeError('La voz todavía no está lista.')
        print('Voz preparada: '+result.get('device','local'),flush=True)
    adb('reverse', 'tcp:8765', 'tcp:8765')
    from server.usb_guardian import ensure_started
    ensure_started(devices[0])
    adb('shell', 'am', 'force-stop', PACKAGE)
    adb('shell', 'run-as', PACKAGE, 'mkdir', '-p', 'files')
    # The token goes directly to private app storage over stdin, never to public temp files.
    adb('shell', 'run-as', PACKAGE, 'sh', '-c', '"cat > files/connection.json"',
        data=json.dumps(config).encode('utf-8'))
    # Validate the private file without displaying its credential.
    installed = json.loads(adb('shell', 'run-as', PACKAGE, 'cat', 'files/connection.json'))
    if installed != config:
        raise RuntimeError('No se pudo vincular la aplicación.')
    launched=adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity').decode(errors='replace')
    time.sleep(1)
    if 'Status: ok' not in launched or not adb('shell', 'pidof', PACKAGE).strip():
        raise RuntimeError('Android no pudo mantener BMO abierto. Revisa el diagnóstico de la aplicación.')
    print('BMO abierto en el teléfono. Mantén pulsada la cara para escribir.', flush=True)
    print('Reconexión USB automática activa para este teléfono.', flush=True)
    print('Para voz, toca la cara y concede tú los permisos que solicite Android.', flush=True)

if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.CalledProcessError) as error:
        print('No se pudo iniciar BMO:', str(error), file=sys.stderr)
        sys.exit(1)
