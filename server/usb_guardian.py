"""Restaura solo el enlace USB de BMO al volver su teléfono autorizado."""
import argparse
from datetime import datetime,timezone
import json
import msvcrt
import os
from pathlib import Path
import re
import subprocess
import socket
import sys
import time
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from server.usb_recovery import Recovery

ROOT=Path(__file__).resolve().parents[1]
PRIVATE=Path(os.environ['LOCALAPPDATA'])/'BMO/private'
ADB=Path(os.environ['LOCALAPPDATA'])/'Android/Sdk/platform-tools/adb.exe'
TARGET=PRIVATE/'usb-target.json'
STATUS=PRIVATE/'usb-status.json'
LOCK=PRIVATE/'usb-guardian.lock'
PORT='tcp:8765'

def write_json(path,data):
    temporary=path.with_suffix('.tmp')
    temporary.write_text(json.dumps(data,ensure_ascii=False),encoding='utf-8')
    temporary.replace(path)

def valid_serial(serial):
    if not isinstance(serial,str) or not re.fullmatch(r'[A-Za-z0-9_-]{4,80}',serial):
        raise ValueError('Identificador de teléfono USB inválido.')
    return serial

def acquire_lock():
    PRIVATE.mkdir(parents=True,exist_ok=True)
    stream=LOCK.open('a+b')
    if stream.tell()==0: stream.write(b'0');stream.flush()
    stream.seek(0)
    try: msvcrt.locking(stream.fileno(),msvcrt.LK_NBLCK,1)
    except OSError: stream.close();return None
    return stream

def adb(serial,*args):
    result=subprocess.run([str(ADB),'-s',valid_serial(serial),*args],capture_output=True,
                          timeout=5,creationflags=subprocess.CREATE_NO_WINDOW,env=dict(os.environ,ADB_USB_LEGACY='1'))
    if result.returncode: raise OSError('El teléfono no está disponible por USB.')
    return result.stdout.decode(errors='replace')

def linked(output):
    return any(line.split()[-2:]==[PORT,PORT] for line in output.splitlines())

def daemon(*args):
    # Arrancar el daemon puede tardar más que una consulta a un teléfono ya conectado.
    # No matar su cliente de arranque antes de que el daemon haya enviado su ACK.
    result=subprocess.run([str(ADB),*args],capture_output=True,timeout=25,creationflags=subprocess.CREATE_NO_WINDOW,env=dict(os.environ,ADB_USB_LEGACY='1'))
    if result.returncode:raise OSError('El puente ADB no respondió')
    return result.stdout.decode(errors='replace')

def ensure_daemon(run=daemon):
    try:
        with socket.create_connection(('127.0.0.1',5037),timeout=.25):return
    except OSError:run('start-server')

def repair(serial,run=adb):
    """No inicia/reinicia apps, no copia credenciales, no toca otros puertos."""
    try:
        if run(serial,'get-state').strip()!='device': return 'esperando teléfono autorizado'
        if linked(run(serial,'reverse','--list')): return 'conectado'
        run(serial,'reverse',PORT,PORT)
        if linked(run(serial,'reverse','--list')): return 'enlace restaurado'
        return 'reintentando enlace'
    except (OSError,subprocess.SubprocessError): return 'esperando teléfono autorizado'

def ensure_started(serial):
    serial=valid_serial(serial)
    PRIVATE.mkdir(parents=True,exist_ok=True)
    write_json(TARGET,{'serial':serial})
    lock=acquire_lock()
    if lock is None: return
    lock.close()
    # El proceso vuelve a tomar el lock; si dos lanzadores coinciden, solo uno queda activo.
    python=Path(sys.executable)
    if python.name.lower()=='pythonw.exe': python=python.with_name('python.exe')
    with open(PRIVATE/'usb-guardian.log','ab') as log:
        process=subprocess.Popen([str(python),str(Path(__file__).resolve())],stdin=subprocess.DEVNULL,
                                 stdout=log,stderr=log,creationflags=subprocess.CREATE_NO_WINDOW)
    deadline=time.monotonic()+6
    while time.monotonic()<deadline:
        lock=acquire_lock()
        if lock is None: return
        lock.close()
        if process.poll() is not None and process.returncode!=0: raise RuntimeError('No se pudo iniciar la reconexión USB automática.')
        time.sleep(.15)
    raise RuntimeError('La reconexión USB automática no respondió.')

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--once',action='store_true')
    args=parser.parse_args()
    lock=acquire_lock()
    if lock is None: return
    previous=None; repairs=0;recovery=Recovery()
    while True:
        try:
            serial=valid_serial(json.loads(TARGET.read_text(encoding='utf-8'))['serial'])
            ensure_daemon()
            state=repair(serial)
            state=recovery.step(serial,state,daemon)
        except (OSError,ValueError,KeyError,subprocess.SubprocessError): state='esperando puente o configuración USB'
        if state=='enlace restaurado': repairs+=1
        # Estado sin audio, conversación ni token. Solo se escribe cuando cambia.
        if state!=previous or state=='enlace restaurado':
            try:
                write_json(STATUS,dict(pid=os.getpid(),state=state,repairs=repairs,daemon_restarts=recovery.restarts,
                                       changed_at=datetime.now(timezone.utc).isoformat()))
                previous=state
            except OSError:
                pass  # Un estado temporalmente bloqueado no debe detener la reconexión.
        if args.once: return
        time.sleep(3)

if __name__=='__main__': main()
