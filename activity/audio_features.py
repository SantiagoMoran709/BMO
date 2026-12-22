"""WASAPI loopback del dispositivo de salida. PCM efímero, nunca se guarda."""
from collections import deque
import threading
import time
import numpy as np

SILENT={'available':False,'scope':'system_mix','rms':0.,'bass':0.,'mid':0.,'treble':0.,'beat':False,'silence':True,'bpm':None}

class Analyzer:
    def __init__(self):
        self.average=.001;self.previous=0.;self.last_beat=-100.;self.intervals=deque(maxlen=8)
    def analyze(self,samples,rate,now):
        x=np.nan_to_num(np.asarray(samples,dtype=np.float32),nan=0,posinf=0,neginf=0)
        if not x.size:return dict(SILENT)
        rms=float(np.sqrt(np.mean(x*x)))
        size=min(4096,len(x));chunk=x[-size:]*np.hanning(size)
        spectrum=np.abs(np.fft.rfft(chunk))/max(1,size)
        hz=np.fft.rfftfreq(size,1/rate)
        def band(lo,hi):return float(min(1,np.sqrt(np.sum(spectrum[(hz>=lo)&(hz<hi)]**2))*12))
        bass,mid,treble=band(35,180),band(180,2000),band(2000,14000)
        energy=bass+mid*.35+treble*.2;flux=max(0,energy-self.previous);self.previous=energy
        self.average=self.average*.94+flux*.06
        beat=rms>.006 and flux>max(.012,self.average*1.7) and now-self.last_beat>.28
        if beat:
            gap=now-self.last_beat
            if .3<gap<1.5:self.intervals.append(gap)
            self.last_beat=now
        bpm=None
        if len(self.intervals)>=4:
            values=np.array(self.intervals)
            if float(values.std()/values.mean())<.22:bpm=round(60/float(np.median(values)))
        return {'available':True,'scope':'system_mix','rms':min(1,rms*4),'bass':bass,'mid':mid,'treble':treble,'beat':bool(beat),'silence':rms<.003,'bpm':bpm}

class Loopback:
    def __init__(self):
        self.enabled=threading.Event();self.closed=threading.Event();self.lock=threading.Lock();self.current=dict(SILENT);self.updated=0
        threading.Thread(target=self.run,daemon=True,name='WASAPI-loopback').start()
    def snapshot(self):
        with self.lock:return dict(self.current) if time.monotonic()-self.updated<.7 else dict(SILENT)
    def set(self,value):
        with self.lock:self.current=value;self.updated=time.monotonic()
    def run(self):
        import pyaudiowpatch as pa
        while not self.closed.is_set():
            if not self.enabled.wait(.5):continue
            try:
                with pa.PyAudio() as audio:
                    device=audio.get_default_wasapi_loopback();rate=int(device['defaultSampleRate']);channels=int(device['maxInputChannels'])
                    analyzer=Analyzer();frames=rate//20;check=time.monotonic()
                    with audio.open(format=pa.paFloat32,channels=channels,rate=rate,input=True,input_device_index=device['index'],frames_per_buffer=frames) as stream:
                        while self.enabled.is_set() and not self.closed.is_set():
                            raw=stream.read(frames,exception_on_overflow=False)
                            mono=np.frombuffer(raw,dtype=np.float32).reshape(-1,channels).mean(axis=1)
                            self.set(analyzer.analyze(mono,rate,time.monotonic()))
                            if time.monotonic()-check>5:
                                check=time.monotonic()
                                if audio.get_default_wasapi_loopback()['index']!=device['index']:break
            except Exception as error:
                self.set(dict(SILENT,error=type(error).__name__));self.closed.wait(2)
            finally:self.set(dict(SILENT))
