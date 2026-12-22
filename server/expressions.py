"""Contrato de expresión y decodificación incremental: solo `text` llega al TTS."""
import json
import math

EMOTIONS = ('neutral','happy','excited','sad','worried','angry','surprised','scared',
            'thoughtful','confused','bored','tired','asleep','laughing','singing',
            'embarrassed','blushing','focused','curious','celebrating')
ANIMATIONS = ('none','nod','bounce','sway','shake','yawn','wake','sleep')
NEUTRAL = {'emotion':'neutral','intensity':0.5,'animation':'none'}
SCHEMA = {'type':'object','properties':{
    'text':{'type':'string'}, 'emotion':{'type':'string','enum':list(EMOTIONS)},
    'intensity':{'type':'number','minimum':0,'maximum':1},
    'animation':{'type':'string','enum':list(ANIMATIONS)},'duration_ms':{'type':'integer','minimum':500,'maximum':30000}},
    'required':['text','emotion','intensity','animation'],'additionalProperties':False}
INSTRUCTION = (' Devuelve JSON con text primero (solo las palabras que vas a decir), emotion, intensity y animation. '
               'Emociones: happy para alegría o un cuento amable, sad para tristeza, worried para preocupación, '
               'excited para emoción fuerte, curious para curiosidad, focused para concentración, neutral para datos. '
               'intensity entre 0 y 1. animation: none normalmente, nod para asentir, bounce para celebrar, '
               'sway para cantar, shake para negar. No describas gestos ni instrucciones dentro de text. '
               'Ejemplo de formato: {"text":"Me alegra verte.","emotion":"happy","intensity":0.7,"animation":"nod"}. '
               'Otras emociones válidas: angry, surprised, scared, thoughtful, confused, bored, tired, asleep, '
               'laughing, singing, embarrassed, blushing, celebrating. Otros gestos válidos: yawn, wake, sleep. '
               'Incluye duration_ms: duración del gesto entre 1000 y 15000 milisegundos.')

def validate_expression(value):
    if not isinstance(value,dict): return dict(NEUTRAL)
    intensity=value.get('intensity')
    if (value.get('emotion') not in EMOTIONS or value.get('animation') not in ANIMATIONS
            or isinstance(intensity,bool) or not isinstance(intensity,(int,float))
            or not math.isfinite(intensity) or not 0<=intensity<=1):
        return dict(NEUTRAL)
    result={k:value[k] for k in NEUTRAL}
    duration=value.get('duration_ms')
    if isinstance(duration,(int,float)) and not isinstance(duration,bool) and math.isfinite(duration) and 500<=duration<=30000:result['duration_ms']=round(duration)
    return result

class ReplyDecoder:
    """No busca claves con regex dentro de cadenas. Tolera fragmentos en mitad de escapes."""
    def __init__(self):
        self.raw=''; self.pos=0; self.state='start'; self.key=''; self.text=''; self.plain=False
        self.text_done=False;self.keys=set()
    def feed(self,chunk):
        self.raw+=chunk
        if len(self.raw)>12000: raise ValueError('Respuesta demasiado larga.')
        output=[]
        if self.plain:
            self.text+=chunk; return chunk
        decoder=json.JSONDecoder()
        while self.pos<len(self.raw):
            if self.state!='text' and self.raw[self.pos].isspace(): self.pos+=1;continue
            c=self.raw[self.pos]
            if self.state=='start':
                if c=='{': self.pos+=1;self.state='key';continue
                if c in '[`': raise ValueError('Formato de respuesta inválido.')
                self.plain=True;self.text=self.raw;return self.raw
            if self.state in ('key','value'):
                if self.state=='key' and c=='}':self.pos+=1;self.state='end';continue
                if self.state=='value' and self.key=='text':
                    if c!='"':raise ValueError('Texto de respuesta inválido.')
                    self.pos+=1;self.state='text';continue
                try:value,end=decoder.raw_decode(self.raw,self.pos)
                except json.JSONDecodeError:break
                if self.state=='value' and not isinstance(value,(str,dict,list)):
                    # Un número puede llegar como «0», «.», «5» en tres fragmentos.
                    if end==len(self.raw) or self.raw[end] not in ' \r\n\t,}':break
                if self.state=='key':
                    if not isinstance(value,str):raise ValueError('Clave inválida.')
                    if value in self.keys:raise ValueError('Clave duplicada.')
                    self.keys.add(value)
                    self.key=value;self.state='colon'
                else:self.state='comma'
                self.pos=end;continue
            if self.state=='colon':
                if c!=':':raise ValueError('Objeto inválido.')
                self.pos+=1;self.state='value';continue
            if self.state=='comma':
                if c==',':self.pos+=1;self.state='key';continue
                if c=='}':self.pos+=1;self.state='end';continue
                raise ValueError('Objeto inválido.')
            if self.state=='end':raise ValueError('Contenido después de la respuesta.')
            if c=='"':self.pos+=1;self.state='comma';self.text_done=True;continue
            if ord(c)<32:raise ValueError('Control inválido en texto.')
            if c=='\\':
                if self.pos+1>=len(self.raw):break
                size=6 if self.raw[self.pos+1]=='u' else 2
                if self.pos+size>len(self.raw):break
                escaped=self.raw[self.pos:self.pos+size]
                decoded=json.loads('"'+escaped+'"')
                if len(decoded)==1 and 0xD800<=ord(decoded)<=0xDBFF:
                    if self.pos+12>len(self.raw):break
                    escaped=self.raw[self.pos:self.pos+12];size=12
                    decoded=json.loads('"'+escaped+'"')
                if any(0xD800<=ord(x)<=0xDFFF for x in decoded):raise ValueError('Unicode inválido.')
                output.append(decoded);self.pos+=size
            else:output.append(c);self.pos+=1
        result=''.join(output);self.text+=result
        return result
    def expression(self):
        try:value=json.loads(self.raw)
        except (ValueError,TypeError):return dict(NEUTRAL)
        # No conceder una emoción a una salida incompleta o con texto incompatible.
        if not isinstance(value,dict) or value.get('text')!=self.text:return dict(NEUTRAL)
        return validate_expression(value)

def decode_reply(raw):
    decoder=ReplyDecoder();decoder.feed(raw)
    return decoder.text.strip(),decoder.expression()
