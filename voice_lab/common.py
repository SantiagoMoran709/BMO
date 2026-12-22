import hashlib
import json
import os
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent
HOME = Path(os.environ['LOCALAPPDATA']) / 'BMO/rvc-lab'
DATA = Path(os.environ.get('BMO_RVC_LAB_DATA',str(HOME/'data'))).resolve()
RUNTIME = HOME / 'Applio'
PYTHON = HOME / 'env/Scripts/python.exe'
REVISION = 'b04a24baec709cbfac1e4bb9e960dde730906b62'

def initialize():
    for name in ('models','datasets','audio','jobs','experiments','uploads','ratings'):
        (DATA/name).mkdir(parents=True, exist_ok=True)

def digest(path):
    value=hashlib.sha256()
    with open(path,'rb') as stream:
        for chunk in iter(lambda: stream.read(1024*1024),b''): value.update(chunk)
    return value.hexdigest()

def write_json(path,value):
    path=Path(path)
    temp=path.with_suffix('.tmp')
    temp.write_text(json.dumps(value,indent=2,ensure_ascii=False),encoding='utf-8')
    temp.replace(path)

def read_json(path):
    return json.loads(Path(path).read_text(encoding='utf-8'))

def identifier(value):
    if not isinstance(value,str) or not re.fullmatch('[a-f0-9]{32}',value):
        raise ValueError('Identificador inválido.')
    return value

def environment(device='cpu'):
    env=os.environ.copy()
    env.update(APPLIO_CONFIG_DIR=str(HOME/'config'),APPLIO_LOGS_DIR=str(DATA/'experiments'),
               APPLIO_ROOT=str(RUNTIME),HF_HUB_DISABLE_TELEMETRY='1',DO_NOT_TRACK='1',
               PYTHONUNBUFFERED='1',OMP_NUM_THREADS='4',MKL_NUM_THREADS='4')
    if device=='cpu': env['CUDA_VISIBLE_DEVICES']='-1'
    env['PYTORCH_NVML_BASED_CUDA_CHECK']='0'
    ffmpeg=list((Path(os.environ['LOCALAPPDATA'])/'Microsoft/WinGet/Packages').glob('Gyan.FFmpeg.Essentials_*/ffmpeg-*/bin'))
    if ffmpeg: env['PATH']=str(ffmpeg[-1])+os.pathsep+env.get('PATH','')
    return env
