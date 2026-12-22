"""Una época técnica sobre audio sintético repetido. NO entrena BMO ni valida calidad."""
import os
from pathlib import Path
import sys
import subprocess
import time
import uuid
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from voice_lab.common import DATA,RUNTIME,PYTHON,initialize,environment,write_json

def main():
    if 'BMO_RVC_LAB_DATA' not in os.environ: raise RuntimeError('Requiere carpeta de prueba aislada.')
    import soundfile as sf
    initialize()
    folder=DATA/'synthetic-dataset'; folder.mkdir(exist_ok=True)
    source=Path(os.environ['LOCALAPPDATA'])/'BMO/private/voice/voz-base-android.wav'
    y,sr=sf.read(source)
    for i in range(6): sf.write(folder/f'{i}.wav',y[:sr*3],sr)
    name='lab_smoke_'+uuid.uuid4().hex
    exp=DATA/'experiments'/name
    commands=[
        ['preprocess','--model-name',name,'--dataset-path',str(folder),'--sample-rate','32000','--cpu-cores','2','--cut-preprocess','Automatic'],
        ['extract','--model-name',name,'--sample-rate','32000','--cpu-cores','2','--gpu','-','--f0-method','rmvpe','--embedder-model','contentvec','--include-mutes','0'],
        ['train','--model-name',name,'--sample-rate','32000','--batch-size','1','--gpu','-','--total-epoch','1','--save-every-epoch','1','--save-only-latest','--checkpointing'],
    ]
    results=[]
    for args in commands:
        logfile=DATA/f'training-{args[0]}.log'
        start=time.perf_counter()
        with logfile.open('wb') as log:
            result=subprocess.run([str(PYTHON),str(RUNTIME/'core.py')]+args,cwd=RUNTIME,
                                  env=environment('cpu'),stdout=log,stderr=log,timeout=600)
        row=dict(stage=args[0],returncode=result.returncode,seconds=time.perf_counter()-start,log=str(logfile))
        results.append(row)
        print(row,flush=True)
        if result.returncode: break
        if args[0]=='preprocess' and not any((exp/'sliced_audios').glob('*.wav')): break
        if args[0]=='extract' and not (exp/'filelist.txt').exists(): break
    models=[str(p) for p in exp.glob('*.pth') if not p.name.startswith(('G_','D_'))]
    indices=[str(p) for p in exp.glob('*.index')]
    report=dict(disclaimer='Una época con seis copias de 3 s de TTS Android. SOLO prueba técnica, sin identidad ni evaluación de BMO.',
                experiment=str(exp),stages=results,exported_models=models,indices=indices,passed=bool(models and indices))
    write_json(Path(__file__).resolve().parents[1]/'qa/rvc-training-smoke.json',report)
    if not report['passed']: raise RuntimeError('El entrenamiento técnico no pasó; consultar registros.')

if __name__=='__main__': main()
