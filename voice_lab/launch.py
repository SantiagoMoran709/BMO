import os
import subprocess
import sys
import time
import urllib.request
import webbrowser
from .common import HOME,ROOT,initialize,read_json

def alive():
    try:
        session=read_json(HOME/'lab-session.json')
        req=urllib.request.Request('http://127.0.0.1:8766/api/state',headers={'Authorization':'Bearer '+session['token']})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(req,timeout=2): pass
        return session
    except (OSError,ValueError): return None

def main():
    initialize()
    session=alive()
    if not session:
        with open(HOME/'server.log','ab') as log:
            process=subprocess.Popen([sys.executable,'-m','voice_lab.server','--no-browser'],cwd=ROOT.parent,
                stdin=subprocess.DEVNULL,stdout=log,stderr=log,creationflags=subprocess.CREATE_NO_WINDOW)
        for _ in range(30):
            session=alive()
            if session: break
            if process.poll() is not None: raise RuntimeError('No inició el laboratorio. Revisa el puerto 8766 y server.log.')
            time.sleep(.2)
        else: raise RuntimeError('El laboratorio no respondió.')
    if '--no-browser' not in sys.argv:
        webbrowser.open('http://127.0.0.1:8766/#'+session['token'])
    print('Laboratorio independiente listo. BMO permanece separado.')

if __name__=='__main__': main()
