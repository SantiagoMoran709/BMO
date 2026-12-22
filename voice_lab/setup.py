"""Instalación reproducible, separada de BMO. Solo descarga código y pesos base públicos."""
import concurrent.futures
import json
import os
from pathlib import Path
import subprocess
import sys
import urllib.request
from .common import HOME,RUNTIME,PYTHON,ROOT,REVISION,digest,initialize,write_json

ASSET_REVISION='ebb35d3dcaee9babcc3dd8d8fbc5fe88e5c32c27'
ASSETS=[
 ('embedders/contentvec/pytorch_model.bin','embedders/contentvec/pytorch_model.bin','d8dd400e054ddf4e6be75dab5a2549db748cc99e756a097c496c099f65a4854e'),
 ('embedders/contentvec/config.json','embedders/contentvec/config.json',None),
 ('predictors/rmvpe.pt','predictors/rmvpe.pt','6d62215f4306e3ca278246188607209f09af3dc77ed4232efdd069798c4ec193'),
 ('pretrained_v2/f0G32k.pth','pretraineds/hifi-gan/f0G32k.pth','2332611297b8d88c7436de8f17ef5f07a2119353e962cd93cda5806d59a1133d'),
 ('pretrained_v2/f0D32k.pth','pretraineds/hifi-gan/f0D32k.pth','bd7134e7793674c85474d5145d2d982e3c5d8124fc7bb6c20f710ed65808fa8a'),
]

def main():
    initialize()
    if not RUNTIME.exists():
        subprocess.run(['git','clone','https://github.com/IAHispano/Applio.git',str(RUNTIME)],check=True)
        subprocess.run(['git','-C',str(RUNTIME),'checkout',REVISION],check=True)
    actual=subprocess.check_output(['git','-C',str(RUNTIME),'rev-parse','HEAD'],text=True).strip()
    if actual!=REVISION: raise RuntimeError('La revisión de Applio difiere de la auditada. No se reemplaza automáticamente.')
    if '--assets-only' not in sys.argv:
        uv=Path(os.environ['USERPROFILE'])/'.local/bin/uv.exe'
        if not uv.exists(): raise RuntimeError('Se necesita uv: https://docs.astral.sh/uv/getting-started/installation/')
        if not PYTHON.exists(): subprocess.run([str(uv),'venv',str(HOME/'env'),'--python','3.11'],check=True)
        subprocess.run([str(uv),'pip','sync','--python',str(PYTHON),str(ROOT/'requirements.lock.txt'),'--torch-backend','cu124'],check=True)
    def fetch(item):
        remote,local,expected=item
        destination=RUNTIME/'rvc/models'/local
        url=f'https://huggingface.co/IAHispano/Applio/resolve/{ASSET_REVISION}/Resources/{remote}'
        destination.parent.mkdir(parents=True,exist_ok=True)
        if not destination.exists() or (expected and digest(destination)!=expected):
            temp=destination.with_suffix(destination.suffix+'.part')
            print('Descargando recurso base:',remote,flush=True)
            subprocess.run(['curl.exe','--fail','--location','--retry','2','--silent','--show-error',
                            '--max-time','600',url,'--output',str(temp)],check=True)
            if expected and digest(temp)!=expected: raise RuntimeError('SHA256 no coincide: '+remote)
            if remote.endswith('.json'): json.loads(temp.read_text(encoding='utf-8'))
            temp.replace(destination)
        return dict(file=local,url=url,sha256=digest(destination),bytes=destination.stat().st_size)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        assets=list(pool.map(fetch,ASSETS))
    write_json(HOME/'installation.json',dict(runtime_revision=REVISION,asset_revision=ASSET_REVISION,assets=assets))
    config=HOME/'config'; config.mkdir(exist_ok=True)
    if not (config/'config.json').exists():
        write_json(config/'config.json',dict(precision='fp16',discord_presence=False,plugins=[],model_author='Local autorizado'))
    print('Entorno y recursos base listos. Aún no hay modelo de voz del personaje.',flush=True)

if __name__=='__main__': main()
