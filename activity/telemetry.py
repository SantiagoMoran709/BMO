"""Sensores reales acotados y metadatos del editor; no lee archivos de código."""
import ctypes
from ctypes import wintypes
import os
from pathlib import Path
import re
import shutil
import subprocess
import threading
import time
import psutil
from server.context_signals import foreground_process, PROGRAMMING

LANGUAGES={'.py':'Python','.java':'Java','.kt':'Kotlin','.js':'JavaScript','.jsx':'React / JavaScript',
           '.ts':'TypeScript','.tsx':'React / TypeScript','.cs':'C#','.cpp':'C++','.c':'C','.h':'C/C++',
           '.html':'HTML','.css':'CSS','.sql':'SQL','.rs':'Rust','.go':'Go','.gd':'GDScript','.json':'JSON',
           '.md':'Markdown','.xml':'XML','.ps1':'PowerShell','.dart':'Dart'}
EDITORS={'code.exe':'Visual Studio Code','devenv.exe':'Visual Studio','pycharm64.exe':'PyCharm',
         'idea64.exe':'IntelliJ IDEA','rider64.exe':'Rider','androidstudio.exe':'Android Studio','studio64.exe':'Android Studio'}

def editor_metadata(process,title):
    """Inferencia conservadora solo a partir del título publicado por el editor."""
    result={'editor':EDITORS.get(process,process),'project':None,'language':None,'active':True}
    parts=re.split(r'\s+[—–-]\s+',title[:500])
    if len(parts)>=3:
        project=parts[-2].strip(' ●*[]')
        if project and project.lower() not in ('welcome','bienvenido','untitled','sin título'):result['project']=project[:100]
    filename=parts[0] if parts else ''
    extension=Path(filename.strip(' ●*')).suffix.lower()
    result['language']=LANGUAGES.get(extension)
    return result

def editor():
    process=foreground_process()
    if process not in PROGRAMMING:return {}
    user=ctypes.WinDLL('user32',use_last_error=True)
    user.GetForegroundWindow.restype=wintypes.HWND
    user.GetWindowTextW.argtypes=[wintypes.HWND,wintypes.LPWSTR,ctypes.c_int]
    handle=user.GetForegroundWindow();buf=ctypes.create_unicode_buffer(501)
    user.GetWindowTextW(handle,buf,501)
    if foreground_process()!=process:return {}
    return editor_metadata(process,buf.value)

class Telemetry:
    def __init__(self):
        self.enabled=threading.Event();self.lock=threading.Lock();self.data={};self.history=[]
        self.smi=shutil.which('nvidia-smi');self.gpu=None;self.gpu_at=0.
        threading.Thread(target=self.run,daemon=True,name='BMO-telemetry').start()
    def snapshot(self):
        with self.lock:return dict(self.data)
    def sample_gpu(self):
        if not self.smi:return None
        try:
            r=subprocess.run([self.smi,'--id=0','--query-gpu=utilization.gpu,temperature.gpu,memory.used,memory.total',
                              '--format=csv,noheader,nounits'],capture_output=True,text=True,timeout=2,
                             creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0))
            values=[float(s.strip()) for s in r.stdout.strip().split(',')]
            if r.returncode or len(values)!=4:return None
            return dict(usage=values[0],temperature_c=values[1],memory_used_mb=values[2],memory_total_mb=values[3])
        except (OSError,ValueError,subprocess.SubprocessError):return None
    def run(self):
        psutil.cpu_percent()
        while True:
            self.enabled.wait()
            try:
                now=time.monotonic();memory=psutil.virtual_memory();battery=psutil.sensors_battery()
                volume=os.environ.get('SystemDrive','C:')+'\\';disk=psutil.disk_usage(volume)
                if now-self.gpu_at>=15:
                    self.gpu=self.sample_gpu();self.gpu_at=now
                cpu=psutil.cpu_percent()
                point={'at':int(time.time()*1000),'cpu':cpu,'ram':memory.percent,'gpu':self.gpu.get('usage') if self.gpu else None}
                self.history.append(point);self.history=self.history[-40:]
                packet={'sample_at_ms':point['at'],'cpu_percent':cpu,'cpu_temperature_c':None,
                        'ram_percent':memory.percent,'ram_used_gb':round(memory.used/1073741824,1),'ram_total_gb':round(memory.total/1073741824,1),
                        'gpu':dict(self.gpu) if self.gpu else None,
                        'battery':{'percent':battery.percent,'charging':battery.power_plugged} if battery else None,
                        'storage':{'volume':volume,'percent':disk.percent,'free_gb':round(disk.free/1073741824,1),'total_gb':round(disk.total/1073741824,1)},
                        'history':list(self.history),'source':'Windows / psutil / NVIDIA SMI'}
                with self.lock:self.data=packet
            except (OSError,psutil.Error):
                with self.lock:self.data={}
            time.sleep(3)
