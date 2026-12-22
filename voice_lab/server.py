"""Laboratorio local independiente, puerto 8766. No tiene ruta de integración con BMO."""
import hmac
import json
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from pathlib import Path
import secrets
import shutil
import subprocess
import sys
import threading
import urllib.parse
import uuid
import webbrowser
from .common import ROOT,DATA,HOME,PYTHON,initialize,identifier,environment,read_json,write_json

PORT=8766
ORIGIN=f'http://127.0.0.1:{PORT}'

class Lab(ThreadingHTTPServer):
    daemon_threads=True
    def __init__(self,port=PORT):
        super().__init__(('127.0.0.1',port),Handler)
        self.token=secrets.token_urlsafe(32)
        self.work=threading.Lock()
        self.processes={}
        self.pending=set()
    def launch(self,job):
        if not PYTHON.exists(): raise ValueError('Primero ejecuta Instalar laboratorio RVC.cmd.')
        if not self.work.acquire(blocking=False): raise ValueError('Ya hay un trabajo en curso. Espera o cancélalo.')
        job_id=uuid.uuid4().hex
        directory=DATA/'jobs'/job_id
        try:
            directory.mkdir()
            write_json(directory/'request.json',job)
        except Exception:
            self.work.release()
            raise
        self.pending.add(job_id)
        def run():
            try:
                with open(directory/'worker.log','wb') as log:
                    process=subprocess.Popen([str(PYTHON),str(ROOT/'worker.py'),str(directory/'request.json')],
                        stdout=log,stderr=log,stdin=subprocess.DEVNULL,env=environment(job.get('device','cpu')),
                        creationflags=subprocess.CREATE_NO_WINDOW)
                    self.processes[job_id]=process
                    try: process.wait(timeout=24*3600 if job['operation']=='train' else 1800)
                    except subprocess.TimeoutExpired:
                        subprocess.run(['taskkill','/PID',str(process.pid),'/T','/F'],capture_output=True)
                        process.wait()
                    if not (directory/'result.json').exists():
                        write_json(directory/'result.json',dict(ok=False,error=f'Trabajo detenido (código {process.returncode}). Consulta el registro.'))
            except Exception as error:
                write_json(directory/'result.json',dict(ok=False,error=str(error)))
            finally:
                self.processes.pop(job_id,None)
                self.work.release()
                self.pending.discard(job_id)
        threading.Thread(target=run,daemon=True).start()
        return dict(job_id=job_id)

def catalog(name):
    return [read_json(p) for p in sorted((DATA/name).glob('*/manifest.json'))]

class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def send(self,status,body,mime='application/json'):
        if not isinstance(body,bytes): body=json.dumps(body,ensure_ascii=False).encode('utf-8')
        self.send_response(status)
        self.send_header('Content-Type',mime)
        self.send_header('Content-Length',str(len(body)))
        self.send_header('Cache-Control','no-store')
        self.send_header('X-Content-Type-Options','nosniff')
        self.send_header('Referrer-Policy','no-referrer')
        self.send_header('Content-Security-Policy',"default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; media-src 'self' blob:; connect-src 'self'; frame-ancestors 'none'")
        self.end_headers(); self.wfile.write(body)
    def auth(self):
        if self.headers.get('Host')!=f'127.0.0.1:{self.server.server_port}':
            self.send(403,{'error':'Host no permitido.'}); return False
        if self.headers.get('Origin') not in (None,ORIGIN):
            self.send(403,{'error':'Origen no permitido.'}); return False
        valid=hmac.compare_digest(self.headers.get('Authorization','').encode(),('Bearer '+self.server.token).encode())
        if not valid: self.send(401,{'error':'Abre el laboratorio con su acceso local.'})
        return valid
    def do_GET(self):
        if self.path=='/':
            self.send(200,(ROOT/'index.html').read_bytes(),'text/html; charset=utf-8'); return
        if not self.auth(): return
        try:
            if self.path=='/api/state':
                jobs=[]
                for p in sorted((DATA/'jobs').glob('*/request.json'),key=lambda p:p.stat().st_mtime,reverse=True)[:30]:
                    result=p.with_name('result.json')
                    jobs.append(dict(id=p.parent.name,operation=read_json(p)['operation'],
                                     running=p.parent.name in self.server.pending,
                                     **(read_json(result) if result.exists() and p.parent.name not in self.server.pending else dict(ok=None))))
                self.send(200,dict(models=catalog('models'),datasets=catalog('datasets'),jobs=jobs,
                                   integration='deshabilitada',data_folder=str(DATA)))
            elif self.path.startswith('/api/audio/'):
                key=identifier(self.path.rsplit('/',1)[1]); path=DATA/'audio'/f'{key}.wav'
                self.send(200,path.read_bytes(),'audio/wav')
            elif self.path.startswith('/api/log/'):
                key=identifier(self.path.rsplit('/',1)[1]); path=DATA/'jobs'/key/'worker.log'
                with path.open('rb') as stream:
                    stream.seek(max(0,path.stat().st_size-16000)); body=stream.read()
                self.send(200,body,'text/plain; charset=utf-8')
            else: self.send(404,{'error':'No existe esa ruta.'})
        except (ValueError,OSError): self.send(404,{'error':'Archivo no disponible.'})
    def do_POST(self):
        if not self.auth(): self.close_connection=True; return
        try:
            length=int(self.headers.get('Content-Length','0'))
            self.connection.settimeout(120)
            if self.path.startswith('/api/upload?'):
                if not 0<length<=700*1024**2: raise ValueError('Tamaño de archivo no permitido (máximo 700 MB).')
                if shutil.disk_usage(DATA).free<length*3+2*1024**3: raise ValueError('No hay suficiente espacio libre para copiar y procesar este archivo.')
                query=urllib.parse.parse_qs(urllib.parse.urlsplit(self.path).query)
                suffix=Path(query.get('name',[''])[0]).suffix.lower()
                if suffix not in ('.pth','.index','.wav','.flac','.mp3','.mp4','.m4a','.ogg'): raise ValueError('Formato no admitido.')
                key=uuid.uuid4().hex
                path=DATA/'uploads'/(key+suffix)
                with path.open('xb') as stream:
                    remaining=length
                    while remaining:
                        chunk=self.rfile.read(min(1024**2,remaining))
                        if not chunk: raise ValueError('Carga incompleta.')
                        stream.write(chunk); remaining-=len(chunk)
                self.send(200,dict(upload_id=key,suffix=suffix)); return
            if not 0<length<=32768: raise ValueError('Petición demasiado grande.')
            data=json.loads(self.rfile.read(length))
            if not isinstance(data,dict): raise ValueError('Petición inválida.')
            def upload(key,suffixes):
                token=identifier(data.get(key))
                matches=[p for p in (DATA/'uploads').glob(token+'.*') if p.suffix in suffixes]
                if len(matches)!=1: raise ValueError('Archivo cargado no encontrado o extensión incorrecta.')
                return str(matches[0])
            def provenance():
                if data.get('authorized') is not True: raise ValueError('Confirma que tienes autorización para este modelo o conjunto de grabaciones.')
                source=data.get('provenance','').strip()
                if not 5<=len(source)<=2000: raise ValueError('Indica procedencia y permiso o licencia de uso.')
                return source
            def name():
                value=data.get('name','').strip()
                if not 1<=len(value)<=100: raise ValueError('Escribe un nombre de hasta 100 caracteres.')
                return value
            def device():
                value=data.get('device','cpu')
                if value not in ('cpu','cuda'): raise ValueError('Dispositivo no válido.')
                return value
            if self.path=='/api/model':
                job=dict(operation='import_model',model_id=uuid.uuid4().hex,name=name(),provenance=provenance(),
                         pth=upload('pth_id',{'.pth'}),index=upload('index_id',{'.index'}) if data.get('index_id') else None)
            elif self.path=='/api/audio':
                job=dict(operation='audio',path=upload('upload_id',{'.wav','.flac','.mp3','.mp4','.m4a','.ogg'}),
                         audio_id=uuid.uuid4().hex,name=data.get('name','Audio')[:100])
            elif self.path=='/api/dataset':
                source=provenance(); folder=data.get('folder','')
                if not Path(folder).is_absolute(): raise ValueError('Usa la ruta absoluta de la carpeta.')
                job=dict(operation='dataset',dataset_id=uuid.uuid4().hex,name=name(),folder=folder,provenance=source)
            elif self.path=='/api/infer':
                model_id=identifier(data.get('model_id')); audio_id=identifier(data.get('audio_id'))
                if not (DATA/'models'/model_id/'manifest.json').exists(): raise ValueError('Primero importa un modelo válido.')
                rate=float(data.get('index_rate',.3))
                if not 0<=rate<=1: raise ValueError('La influencia del índice debe estar entre 0 y 1.')
                job=dict(operation='infer',model_id=model_id,audio_id=audio_id,index_rate=rate,device=device(),
                         outputs=[uuid.uuid4().hex,uuid.uuid4().hex])
            elif self.path=='/api/train':
                dataset=identifier(data.get('dataset_id')); epochs=int(data.get('epochs',30))
                if not 1<=epochs<=1000: raise ValueError('Elige entre 1 y 1000 épocas.')
                if not (DATA/'datasets'/dataset/'manifest.json').exists(): raise ValueError('Importa primero muestras autorizadas.')
                job=dict(operation='train',dataset_id=dataset,experiment_id=uuid.uuid4().hex,name=name(),epochs=epochs,device=device())
            elif self.path=='/api/hardware': job=dict(operation='hardware',device='cuda')
            elif self.path=='/api/cancel':
                key=identifier(data.get('job_id')); process=self.server.processes.get(key)
                if not process or process.poll() is not None: raise ValueError('Ese trabajo ya terminó.')
                subprocess.run(['taskkill','/PID',str(process.pid),'/T','/F'],capture_output=True,check=True)
                self.send(200,dict(cancelled=True)); return
            elif self.path=='/api/rating':
                key=identifier(data.get('job_id'))
                result=read_json(DATA/'jobs'/key/'result.json')
                if read_json(DATA/'jobs'/key/'request.json')['operation']!='infer' or not result.get('ok'): raise ValueError('Selecciona una conversión terminada.')
                scores={k:int(data[k]) for k in ('quality','pronunciation','timbre','expressivity')}
                if any(not 1<=v<=5 for v in scores.values()): raise ValueError('Puntúa de 1 a 5.')
                write_json(DATA/'ratings'/f'{uuid.uuid4().hex}.json',dict(job_id=key,scores=scores,
                    notes=str(data.get('notes',''))[:2000],approved_for_bmo=False))
                self.send(200,dict(saved=True,integration=False)); return
            else: self.send(404,{'error':'No existe esa acción.'}); return
            self.send(202,self.server.launch(job))
        except (ValueError,KeyError,TypeError,OSError) as error:
            self.close_connection=True
            self.send(400,dict(error=str(error)))

def main():
    initialize()
    server=Lab()
    previous=HOME/'lab-session.json'
    if previous.exists():
        try:
            saved=read_json(previous).get('token','')
            if isinstance(saved,str) and len(saved)>=32: server.token=saved
        except (OSError,ValueError): pass
    write_json(HOME/'lab-session.json',dict(pid=__import__('os').getpid(),port=PORT,token=server.token))
    url=ORIGIN+'/#'+server.token
    print('Laboratorio RVC abierto en 127.0.0.1:8766. BMO sigue separado.',flush=True)
    if '--no-browser' not in sys.argv: webbrowser.open(url)
    server.serve_forever()

if __name__=='__main__': main()
