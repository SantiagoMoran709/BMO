"""Canal persistente autenticado: última instantánea y portadas acotadas en RAM."""
from collections import OrderedDict
import base64
import copy
import json
import os
from pathlib import Path
import re
import subprocess
import threading
import time

class ActivityService:
    def __init__(self,start=False):
        self.condition=threading.Condition();self.state={};self.sequence=0;self.updated=0.;self.art=OrderedDict()
        self.process=None;self.closed=threading.Event();self.write_lock=threading.Lock();self.error='No iniciado';self.clients=threading.BoundedSemaphore(4)
        self.phone_seen=0.;self.starts=0
        self.consumers=0
        if start:threading.Thread(target=self.run,daemon=True,name='BMO-activity').start()
    def ingest(self,item):
        with self.condition:
            kind=item.get('type')
            if kind=='art':
                key=item.get('id','')
                if not re.fullmatch('[a-f0-9]{64}',key):raise ValueError('Imagen inválida')
                raw=base64.b64decode(item.get('data',''),validate=True)
                if not 0<len(raw)<=400000 or not raw.startswith(b'\xff\xd8'):raise ValueError('Imagen inválida')
                import hashlib
                if hashlib.sha256(raw).hexdigest()!=key:raise ValueError('Imagen incompatible')
                self.art.pop(key,None);self.art[key]=raw
                while len(self.art)>24:self.art.popitem(last=False)
            elif kind=='state':
                self.state={k:v for k,v in item.items() if k!='type'};self.updated=time.monotonic();self.error=''
            elif kind in ('error','warning'):self.error=str(item.get('component',''))+': '+str(item.get('error',''))
            self.sequence+=1;self.condition.notify_all()
    def snapshot(self,diagnostic=False):
        with self.condition:
            alive=time.monotonic()-self.updated<3 and bool(self.state)
            result=copy.deepcopy(self.state) if alive else {'primary':{},'media':{},'game':{},'audio':{},'event':'CONNECTION_LOST','event_id':-1}
            if not diagnostic:result.pop('sessions',None)
            return {**result,'connected':alive,'seq':self.sequence,'error':self.error,
                    'observer_restarts':max(0,self.starts-1),'phone_connected':time.monotonic()-self.phone_seen<5}
    def wait(self,sequence,timeout=2,diagnostic=False):
        with self.condition:
            self.condition.wait_for(lambda:self.sequence!=sequence or self.closed.is_set(),timeout)
            return self.snapshot(diagnostic)
    def browser(self,media):
        return self.send({'type':'browser','media':media})
    def subscribe(self,delta):
        with self.condition:self.consumers=max(0,self.consumers+delta)
        self.send({'type':'consumer','active':self.consumers>0})
    def send(self,value):
        process=self.process
        if process is None or process.poll() is not None:return False
        with self.write_lock:
            try:process.stdin.write(json.dumps(value)+'\n');process.stdin.flush();return True
            except OSError:return False
    def run(self):
        root=Path(__file__).resolve().parents[1]
        python=Path(os.environ['LOCALAPPDATA'])/'BMO/activity-env/Scripts/python.exe'
        if not python.exists():self.error='Falta instalar activity-env';return
        while not self.closed.is_set():
            try:
                self.starts+=1
                self.process=subprocess.Popen([str(python),str(root/'activity/windows_observer.py')],cwd=str(root),
                    stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,encoding='utf-8',
                    creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0),bufsize=1)
                self.send({'type':'consumer','active':self.consumers>0})
                for line in self.process.stdout:
                    if self.closed.is_set():break
                    if len(line)>600000:raise ValueError('Actividad demasiado grande')
                    self.ingest(json.loads(line))
                self.error='Observador desconectado'
            except Exception as error:self.error='Observador: '+type(error).__name__
            finally:
                if self.process and self.process.poll() is None:self.process.terminate()
                self.closed.wait(2)
    def close(self):
        self.closed.set()
        with self.condition:self.condition.notify_all()
        if self.process and self.process.poll() is None:self.process.terminate()
