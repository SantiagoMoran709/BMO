"""Puente de texto autenticado. Solo loopback, sin herramientas ni ejecución de órdenes."""
import argparse
import hmac
import json
import threading
import time
import sys
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from voice.engine import VoiceEngine
from server.behavior import SYSTEM,story_request,needs_correction,prompt_for,arithmetic_reply,narrative_instruction
from server.behavior import fast_reply
from server.streaming import build_payload,stream_reply
from server.expressions import decode_reply,NEUTRAL
from server.context_signals import snapshot
from server.activity_service import ActivityService

def validate_messages(value):
    if not isinstance(value, list) or not 1 <= len(value) <= 12:
        raise ValueError('La conversación debe tener entre 1 y 12 mensajes.')
    result = []
    for item in value:
        if not isinstance(item, dict) or item.get('role') not in ('user', 'assistant'):
            raise ValueError('Rol de mensaje no permitido.')
        content = item.get('content')
        if not isinstance(content, str) or not content.strip() or len(content) > 2000:
            raise ValueError('Cada mensaje debe contener entre 1 y 2000 caracteres.')
        result.append({'role': item['role'], 'content': content.strip()})
    if result[-1]['role'] != 'user':
        raise ValueError('El último mensaje debe ser del usuario.')
    if sum(len(m['content']) for m in result) > 6000:
        raise ValueError('La conversación es demasiado larga. Inicia una nueva.')
    return result

def ollama_request(payload,path='/api/chat'):
    body=json.dumps(payload).encode()
    req = urllib.request.Request('http://127.0.0.1:11434'+path, data=body,
                                 headers={'Content-Type': 'application/json'})
    # Do not route local conversation through a system HTTP proxy.
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    with opener.open(req, timeout=100) as response:
        return json.load(response)

def warm_ollama():
    ollama_request({'model':'bmo','prompt':'','stream':False,'keep_alive':'30m',
                    'options':{'num_ctx':2048,'num_gpu':0}},'/api/generate')

def ollama(messages):
    started=time.perf_counter()
    direct,method=fast_reply(messages[-1]['content'])
    if direct is not None:
        return {'reply':direct,'truncated':False,'expression':dict(NEUTRAL,emotion='happy' if method=='greeting' else 'neutral'),'timings':{'chat_ms':0,'method':method,'corrected':False}}
    payload,mode=build_payload(messages)
    result=ollama_request(payload)
    reply,expression = decode_reply(result.get('message', {}).get('content', ''))
    corrected=needs_correction(messages[-1]['content'],reply)
    if corrected:
        payload['messages'][0]['content']+=' Resuelve ahora la petición tú, sin repetirla ni delegarla.'
        result=ollama_request(payload)
        reply,expression=decode_reply(result.get('message',{}).get('content',''))
        if needs_correction(messages[-1]['content'],reply): raise ValueError('El modelo repitió la petición en lugar de responder.')
    if not reply:
        raise ValueError('El modelo no produjo una respuesta final.')
    return {'reply': reply, 'expression':expression, 'truncated': result.get('done_reason') == 'length',
            'timings':{'chat_ms':round((time.perf_counter()-started)*1000),'load_ms':round(result.get('load_duration',0)/1e6),
                       'decode_ms':round(result.get('eval_duration',0)/1e6),'tokens':result.get('eval_count',0),'corrected':corrected}}

class Server(ThreadingHTTPServer):
    daemon_threads = True
    def __init__(self, port, token,activity=False):
        super().__init__(('127.0.0.1', port), Handler)
        self.token = token
        self.inference = threading.Lock()
        self.voice = VoiceEngine()
        self.activity=ActivityService(start=activity)
    def server_close(self):
        self.activity.close();super().server_close()

class Handler(BaseHTTPRequestHandler):
    server_version = 'BMO/0.1'
    def log_message(self, *_):
        pass  # No conversation text or credentials in access logs.

    def discard_body(self):
        # Draining small rejected POST bodies avoids a Windows TCP reset hiding
        # the 401/404 response when the peer has already sent its payload.
        if self.command != 'POST':
            return
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if 0 < length <= 32000:
                self.connection.settimeout(2)
                self.rfile.read(length)
        except (ValueError, OSError):
            pass

    def reply(self, code, data):
        body = json.dumps(data, ensure_ascii=False).encode('utf-8')
        self.send_response(code)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(body)

    def authorized(self):
        expected = 'Bearer ' + self.server.token
        if not hmac.compare_digest(self.headers.get('Authorization', '').encode(), expected.encode()):
            self.discard_body()
            self.reply(401, {'error': 'Conexión no autorizada.'})
            return False
        return True

    def do_GET(self):
        if not self.authorized():
            return
        if self.path in ('/activity/stream','/activity/diagnostic_stream'):
            if not self.server.activity.clients.acquire(blocking=False):self.reply(429,{'error':'Demasiadas conexiones'});return
            try:
                self.server.activity.subscribe(1);self.connection.settimeout(4)
                self.send_response(200);self.send_header('Content-Type','application/x-ndjson; charset=utf-8')
                self.send_header('Cache-Control','no-store');self.send_header('Connection','close');self.end_headers();self.close_connection=True
                sequence=-1
                while not self.server.activity.closed.is_set():
                    state=self.server.activity.wait(sequence,diagnostic=self.path=='/activity/diagnostic_stream');sequence=state['seq'];self.server.activity.phone_seen=time.monotonic()
                    self.wfile.write(json.dumps(state,ensure_ascii=True).encode()+b'\n');self.wfile.flush()
            except (OSError,TimeoutError):pass
            finally:self.server.activity.subscribe(-1);self.server.activity.clients.release()
            return
        if self.path in ('/activity/status','/activity/diagnostics'):
            self.reply(200,self.server.activity.snapshot(diagnostic=self.path.endswith('diagnostics')));return
        if self.path.startswith('/activity/art/'):
            key=self.path[len('/activity/art/'):]
            with self.server.activity.condition:raw=self.server.activity.art.get(key)
            if raw is None:self.reply(404,{'error':'Portada no disponible'});return
            try:
                self.send_response(200);self.send_header('Content-Type','image/jpeg');self.send_header('Content-Length',str(len(raw)))
                self.send_header('Cache-Control','private, max-age=300');self.end_headers();self.wfile.write(raw)
            except OSError:pass
            return
        if self.path == '/context':
            self.reply(200,snapshot())
            return
        if self.path == '/health':
            self.reply(200, {'status': 'ok', 'model': 'bmo', 'transport': 'usb-loopback',
                             'voice_ready': self.server.voice.model is not None,
                             'voice_device': self.server.voice.device})
        else:
            self.reply(404, {'error': 'Ruta no encontrada.'})

    def do_POST(self):
        if not self.authorized():
            return
        if self.path=='/browser/media':
            try:
                from server.browser_media import validate
                length=int(self.headers.get('Content-Length','0'))
                if not 0<length<=16000:raise ValueError()
                self.connection.settimeout(3);value=validate(json.loads(self.rfile.read(length)))
                self.reply(200,{'accepted':self.server.activity.browser(value)})
            except (ValueError,TimeoutError,UnicodeError):self.reply(400,{'error':'Sesión de navegador inválida'})
            return
        if self.path == '/warmup':
            self.discard_body()
            if not self.server.voice.lock.acquire(blocking=False):
                self.reply(429, {'error': 'La voz se está preparando.'})
                return
            try:
                self.server.voice.load()
                warm_ollama()
                self.reply(200, {'ready': True, 'device': self.server.voice.device})
            except Exception:
                self.reply(503, {'error': 'No pude preparar BMO. Comprueba que Ollama esté abierto.'})
            finally:
                self.server.voice.lock.release()
            return
        if self.path == '/speech':
            self.speech()
            return
        if self.path not in ('/chat','/chat_stream'):
            self.discard_body()
            self.reply(404, {'error': 'Ruta no encontrada.'})
            return
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if not 0 < length <= 32000:
                raise ValueError('Tamaño de petición no permitido.')
            if self.headers.get_content_type() != 'application/json':
                raise ValueError('Se requiere JSON.')
            self.connection.settimeout(10)
            payload = json.loads(self.rfile.read(length))
            if not isinstance(payload, dict):
                raise ValueError('Petición inválida.')
            messages = validate_messages(payload.get('messages'))
        except (ValueError, UnicodeError, TimeoutError):
            self.reply(400, {'error': 'Petición inválida o conversación demasiado larga.'})
            return
        if not self.server.inference.acquire(blocking=False):
            self.reply(429, {'error': 'BMO está respondiendo. Inténtalo de nuevo.'})
            return
        try:
            if self.path=='/chat_stream':
                self.send_response(200)
                self.send_header('Content-Type','application/x-ndjson; charset=utf-8')
                self.send_header('Cache-Control','no-store')
                self.send_header('Connection','close')
                self.end_headers();self.close_connection=True
                def emit(event):
                    self.wfile.write(json.dumps(event,ensure_ascii=False).encode('utf-8')+b'\n');self.wfile.flush()
                try:
                    for event in stream_reply(messages,ollama_request): emit(event)
                except (OSError,ValueError):
                    try: emit({'type':'error','error':'No pude completar la respuesta. Comprueba Ollama y la conexión.'})
                    except OSError: pass
            else:
                self.reply(200, ollama(messages))
        except (OSError, ValueError, urllib.error.URLError):
            self.reply(503, {'error': 'No pude consultar el modelo. Comprueba que Ollama esté abierto.'})
        finally:
            self.server.inference.release()

    def speech(self):
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if not 0 < length <= 4000 or self.headers.get_content_type() != 'application/json':
                raise ValueError()
            self.connection.settimeout(10)
            payload = json.loads(self.rfile.read(length))
            text = payload.get('text') if isinstance(payload, dict) else None
            if not isinstance(text, str) or not 1 <= len(text.strip()) <= 500:
                raise ValueError()
        except (ValueError, UnicodeError, TimeoutError):
            self.reply(400, {'error': 'Texto de voz inválido (máximo 500 caracteres).'})
            return
        try:
            audio = self.server.voice.generate(text.strip())
        except BlockingIOError:
            self.reply(429, {'error': 'La voz está ocupada.'})
            return
        except Exception:
            self.reply(503, {'error': 'Voz de referencia no disponible en la laptop.'})
            return
        try:
            self.send_response(200)
            self.send_header('Content-Type', 'audio/wav')
            self.send_header('Content-Length', str(len(audio)))
            self.send_header('Cache-Control', 'no-store')
            self.end_headers()
            self.wfile.write(audio)
        except OSError:
            pass  # Cerrar la app o cancelar audio puede cerrar el socket antes del WAV.

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--config', type=Path, required=True)
    args = parser.parse_args()
    config = json.loads(args.config.read_text(encoding='utf-8'))
    if not isinstance(config.get('token'), str) or len(config['token']) < 32:
        raise ValueError('Credencial local inválida.')
    server = Server(8765, config['token'],activity=True)
    print('BMO listo en loopback:8765; sin registro de conversaciones.', flush=True)
    server.serve_forever()

if __name__ == '__main__':
    main()
