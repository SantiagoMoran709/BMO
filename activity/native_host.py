"""Native Messaging: la credencial del puente nunca se entrega a la extensión."""
import json
import os
from pathlib import Path
import struct
import sys
import urllib.request

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from server.browser_media import validate

def run():
    config=json.loads((Path(os.environ['LOCALAPPDATA'])/'BMO/private/connection.json').read_text(encoding='utf-8'))
    while True:
        header=sys.stdin.buffer.read(4)
        if len(header)!=4:return
        size=struct.unpack('<I',header)[0]
        if not 0<size<=16000:return
        raw=sys.stdin.buffer.read(size)
        if len(raw)!=size:return
        accepted=False
        try:
            media=json.loads(raw);validate(media)
            body=json.dumps(media).encode()
            req=urllib.request.Request('http://127.0.0.1:8765/browser/media',data=body,
                headers={'Content-Type':'application/json','Authorization':'Bearer '+config['token']})
            with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(req,timeout=2) as response:accepted=json.load(response).get('accepted',False)
        except Exception:pass
        reply=json.dumps({'accepted':accepted}).encode();sys.stdout.buffer.write(struct.pack('<I',len(reply))+reply);sys.stdout.buffer.flush()

if __name__=='__main__':run()
