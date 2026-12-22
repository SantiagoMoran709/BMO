"""Streaming NDJSON local de texto, sin registrar peticiones ni audio."""
from contextlib import closing
from server.expressions import ReplyDecoder,decode_reply,SCHEMA,INSTRUCTION,NEUTRAL
import json
import re
import time
import urllib.request
from server.behavior import normalized,prompt_for,narrative_instruction,needs_correction,fast_reply,response_mode

class TextParts:
    def __init__(self): self.buffer='';self.first=True
    def feed(self,text,final=False):
        self.buffer+=text
        result=[]
        while self.buffer.strip():
            self.buffer=self.buffer.lstrip()
            limit=80 if self.first else 130
            cut=None
            # Esperar al espacio posterior evita confundir un decimal con un punto final.
            for match in re.finditer(r'[.!?…]["\'»”]?(?=\s)',self.buffer):
                if 24<=match.end()<=limit: cut=match.end();break
            if cut is None:
                if final and len(self.buffer)<=limit: cut=len(self.buffer)
                elif len(self.buffer)>limit:
                    cut=self.buffer.rfind(' ',0,limit+1)
                    if cut<1: cut=limit
                else: break
            part=self.buffer[:cut].strip();self.buffer=self.buffer[cut:]
            if part: result.append(part);self.first=False
        return result

def build_payload(messages,stream=False):
    text=messages[-1]['content']; mode=response_mode(text)
    copied=[dict(m) for m in messages]
    system=prompt_for(text)
    if mode=='short':
        system+=' Esta petición es breve: responde directamente en una frase, normalmente 10–20 palabras; usa dos solo si hace falta.'
        copied[-1]['content']+='\nResponde de forma breve y directa, sin repetir mi pregunta.'
    elif mode=='story':
        copied[-1]['content']+='\nCuenta el relato completo con desenlace, en cuatro frases cortas y unas 50–70 palabras. No escribas una sinopsis.'
        system+=' Ejemplo de narración (inventa otra): Había una flor que quería viajar. Una mariposa le prestó sus alas. Juntas recorrieron el jardín. Al volver, la flor sembró un nuevo hogar.'
    elif mode=='detail':
        system+=' La persona pidió desarrollo: responde con el detalle necesario, manteniendo las frases claras.'
    copied[-1]['content']+='\nDevuelve solo JSON. La respuesta natural y completa, sin resumirla en palabras sueltas, va dentro de text.'
    budgets={'short':80,'story':224,'creative':192,'detail':320}
    return {'model':'bmo','stream':stream,'keep_alive':'30m',
            'format':'json', 'messages':[{'role':'system','content':system+INSTRUCTION}]+copied,
            'options':{'num_ctx':2048,'num_gpu':0,'num_predict':budgets[mode]+48,'temperature':.25}},mode

def ollama_events(payload):
    req=urllib.request.Request('http://127.0.0.1:11434/api/chat',data=json.dumps(payload).encode(),
                               headers={'Content-Type':'application/json'})
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    with opener.open(req,timeout=100) as response:
        for line in response:
            if len(line)>32000: raise ValueError('Fragmento del modelo demasiado grande.')
            if line.strip():
                item=json.loads(line)
                if item.get('error'): raise ValueError('El modelo interrumpió la respuesta.')
                yield item

def stream_reply(messages,request_once,events=None):
    started=time.perf_counter();direct,method=fast_reply(messages[-1]['content'])
    if direct is not None:
        yield {'type':'part','text':direct,'index':0}
        yield {'type':'done','reply':direct,'truncated':False,'expression':dict(NEUTRAL,emotion='happy' if method=='greeting' else 'neutral'),'timings':{'chat_ms':0,'first_part_ms':0,'method':method,'mode':'short','corrected':False}}
        return
    payload,mode=build_payload(messages,True)
    decoder=ReplyDecoder();buffer=TextParts();full='';published=0;withheld=False;final=None;first_ms=None
    source=(events or ollama_events)(payload)
    with closing(source):
        for item in source:
            text=item.get('message',{}).get('content','')
            if not isinstance(text,str): raise ValueError('Texto inválido del modelo.')
            text=decoder.feed(text)
            full+=text
            if len(full)>6000: raise ValueError('Respuesta demasiado larga.')
            for part in buffer.feed(text,final=decoder.text_done):
                if not published:
                    q,p=normalized(messages[-1]['content']),normalized(part)
                    if needs_correction(messages[-1]['content'],part) or (len(p)>12 and q.startswith(p)):
                        withheld=True
                if not withheld:
                    if first_ms is None: first_ms=round((time.perf_counter()-started)*1000)
                    yield {'type':'part','text':part,'index':published};published+=1
            if item.get('done'):
                final=item;break
    if final is None: raise ValueError('La respuesta se interrumpió antes de terminar.')
    full=full.strip()
    corrected=needs_correction(messages[-1]['content'],full)
    if corrected:
        if published: raise ValueError('El modelo devolvió la petición en lugar de responder.')
        retry=dict(payload);retry['stream']=False
        retry['messages']=[dict(m) for m in payload['messages']]
        retry['messages'][0]['content']+=' Resuelve ahora la petición tú, sin repetirla ni delegarla.'
        final=request_once(retry)
        full,expression=decode_reply(final.get('message',{}).get('content',''))
        if needs_correction(messages[-1]['content'],full): raise ValueError('El modelo repitió la petición.')
    if withheld or not published:
        buffer=TextParts()
        remaining=buffer.feed(full,final=True)
    else:
        remaining=buffer.feed('',final=True)
    for part in remaining:
        if first_ms is None: first_ms=round((time.perf_counter()-started)*1000)
        yield {'type':'part','text':part,'index':published};published+=1
    if not full: raise ValueError('El modelo no produjo texto.')
    if not corrected: expression=decoder.expression()
    yield {'type':'done','reply':full,'expression':expression,'truncated':final.get('done_reason')=='length',
           'timings':{'chat_ms':round((time.perf_counter()-started)*1000),'first_part_ms':first_ms,
                      'mode':mode,'corrected':corrected,'tokens':final.get('eval_count',0),
                      'load_ms':round(final.get('load_duration',0)/1e6)}}
