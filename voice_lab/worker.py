"""Trabajos ML en procesos separados. Ninguna ruta escribe en BMO/voice ni Android."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import uuid
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from voice_lab.common import DATA,HOME,RUNTIME,digest,write_json,read_json

def inspect_model(pth,index=None):
    import torch
    checkpoint=torch.load(pth,map_location='cpu',weights_only=True)
    if not isinstance(checkpoint,dict) or not isinstance(checkpoint.get('weight'),dict):
        raise ValueError('No es un modelo RVC exportado. Los checkpoints G_/D_ de entrenamiento no se importan directamente.')
    config=checkpoint.get('config')
    version=checkpoint.get('version','v1')
    if not isinstance(config,(list,tuple)) or len(config)!=18 or version not in ('v1','v2'):
        raise ValueError('Se admite RVC v1/v2 exportado, con config de 18 elementos.')
    rate=int(config[-1])
    if rate not in (24000,32000,40000,48000): raise ValueError('Frecuencia del modelo no compatible.')
    weight=checkpoint['weight']
    if checkpoint.get('embedder_model') not in (None,'contentvec'):
        raise ValueError('Esta versión del laboratorio admite modelos entrenados con ContentVec. El modelo indica otro codificador.')
    if (config[0] not in (513,1025) or not 1<=int(config[1])<=128 or
        any(not isinstance(config[i],int) or not 1<=config[i]<=8192 for i in (2,3,4,5,6,7,13,15,16))):
        raise ValueError('Arquitectura RVC no compatible o configuración inválida.')
    if not any(k.startswith('dec.conv_pre.') for k in weight) or not any(k.startswith('flow.flows.') for k in weight):
        raise ValueError('Faltan pesos del decodificador o del flujo RVC.')
    dim=768 if version=='v2' else 256
    if 'emb_g.weight' not in weight or 'enc_p.emb_phone.weight' not in weight:
        raise ValueError('Faltan pesos de voz o del codificador RVC.')
    if weight['enc_p.emb_phone.weight'].shape[1]!=dim: raise ValueError('Versión y dimensión del codificador no coinciden.')
    result=dict(version=version,sample_rate=rate,dimension=dim,f0=bool(checkpoint.get('f0',1)),
                speakers=int(weight['emb_g.weight'].shape[0]),vocoder=checkpoint.get('vocoder','HiFi-GAN'),
                pth_sha256=digest(pth),index=None)
    if result['vocoder']!='HiFi-GAN': raise ValueError('Esta primera versión admite vocoder HiFi-GAN convencional.')
    if index:
        import faiss
        ix=faiss.read_index(str(index))
        if ix.d!=dim or ix.ntotal<1: raise ValueError('Índice vacío o incompatible con la dimensión del modelo.')
        result['index']=dict(dimension=ix.d,vectors=ix.ntotal,sha256=digest(index))
    return result

def metrics(path):
    import numpy as np
    import soundfile as sf
    y,sr=sf.read(path,dtype='float32',always_2d=True)
    if not len(y) or not np.isfinite(y).all(): raise ValueError('Audio vacío o inválido.')
    return dict(seconds=len(y)/sr,sample_rate=sr,channels=y.shape[1],
                peak=float(np.max(np.abs(y))),rms=float(np.sqrt(np.mean(y*y))),
                clipped_samples=int((np.abs(y)>=.99997).sum()))

def audio(job):
    output=DATA/'audio'/f"{job['audio_id']}.wav"
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-nostdin','-i',job['path'],
                    '-t','120','-vn','-ac','1','-ar','40000','-c:a','pcm_s16le',str(output)],check=True)
    return dict(audio_id=job['audio_id'],name=job['name'],**metrics(output))

def hardware():
    import torch,psutil
    result=dict(torch=torch.__version__,cuda=torch.cuda.is_available(),ram_gib=psutil.virtual_memory().total/2**30,
                available_ram_gib=psutil.virtual_memory().available/2**30)
    if result['cuda']:
        torch.set_num_threads(2)
        a=torch.ones((128,128),device='cuda')
        assert float((a@a)[0,0])==128
        free,total=torch.cuda.mem_get_info()
        result.update(gpu=torch.cuda.get_device_name(),vram_gib=total/2**30,free_vram_gib=free/2**30,
                      cuda_matmul='passed')
        result['nvidia_smi_free_gib']=physical_free_gib()
    return result

def physical_free_gib():
    try:
        value=subprocess.check_output(['nvidia-smi','--query-gpu=memory.free','--format=csv,noheader,nounits'],text=True,timeout=8)
        return float(value.splitlines()[0])/1024
    except (OSError,ValueError,subprocess.SubprocessError): return None

def check_gpu(training=False):
    import torch
    if not torch.cuda.is_available(): raise ValueError('CUDA no está disponible.')
    free,_=torch.cuda.mem_get_info()
    minimum=3.1 if training else 1.5
    physical=physical_free_gib()
    available=min(free/2**30,physical) if physical is not None else free/2**30
    if available<minimum:
        raise ValueError(f'Se necesitan al menos {minimum} GiB libres para intentar este trabajo GPU. Cierra otras cargas GPU o usa CPU. El laboratorio no detiene BMO.')

def import_model(job):
    folder=DATA/'models'/job['model_id']
    folder.mkdir()
    pth=folder/'voice.pth'
    shutil.copyfile(job['pth'],pth)
    index=None
    if job.get('index'):
        index=folder/'voice.index'; shutil.copyfile(job['index'],index)
    try:
        info=inspect_model(pth,index)
        # Comprobar que la arquitectura se puede construir y cargar en el motor real.
        from rvc.infer.infer import VoiceConverter
        from rvc.configs.config import inference_config
        config=inference_config(); config.device='cpu'
        converter=VoiceConverter(config)
        converter.get_vc(str(pth),0)
        del converter
        info.update(id=job['model_id'],name=job['name'],provenance=job['provenance'],authorized=True,
                    approved_for_bmo=False)
        write_json(folder/'manifest.json',info)
        return info
    except Exception:
        # El directorio incompleto queda fuera del catálogo: solo se listan manifests.
        raise

def import_dataset(job):
    import numpy as np
    import soundfile as sf
    from scipy.signal import resample_poly
    import math
    source=Path(job['folder']).resolve(strict=True)
    if not source.is_dir(): raise ValueError('La ruta debe ser una carpeta de audios autorizados.')
    files=sorted(p for p in source.iterdir() if p.is_file() and p.suffix.lower() in ('.wav','.flac'))
    if not 2<=len(files)<=2000: raise ValueError('Usa entre 2 y 2000 WAV/FLAC: grabaciones separadas para entrenamiento y validación.')
    import random
    random.Random(42).shuffle(files)
    target=DATA/'datasets'/job['dataset_id']
    (target/'train').mkdir(parents=True); (target/'holdout').mkdir()
    entries=[]; total=0; hashes=set()
    # Validación por archivo original: no mezclar cortes de una misma toma entre conjuntos.
    held=max(1,round(len(files)*.2))
    for i,path in enumerate(files):
        if path.stat().st_size>500*1024**2: raise ValueError('Un audio supera 500 MB; divídelo antes.')
        source_hash=digest(path)
        if source_hash in hashes: raise ValueError('Hay grabaciones duplicadas. Repetir el mismo archivo no aporta minutos de voz distintos.')
        hashes.add(source_hash)
        y,sr=sf.read(path,dtype='float32',always_2d=True)
        if sr<16000 or len(y)/sr<1 or not np.isfinite(y).all(): raise ValueError(f'Audio inválido: {path.name}')
        y=y.mean(axis=1)
        divisor=math.gcd(sr,32000)
        y=resample_poly(y,32000//divisor,sr//divisor)
        part='holdout' if i<held else 'train'
        output=target/part/f'{i:04}.wav'
        sf.write(output,y,32000,subtype='PCM_16')
        seconds=len(y)/32000; total+=seconds
        entries.append(dict(original=path.name,source_sha256=source_hash,split=part,**metrics(output)))
    result=dict(id=job['dataset_id'],name=job['name'],authorized=True,provenance=job['provenance'],
                seconds=total,files=entries,train_seconds=sum(x['seconds'] for x in entries if x['split']=='train'),
                note='La duración incluye silencios. Revisar limpieza, una sola voz y derechos antes de entrenar.')
    write_json(target/'manifest.json',result)
    return result

def infer(job):
    import torch
    from rvc.infer.infer import VoiceConverter
    from rvc.configs.config import inference_config
    modeldir=DATA/'models'/job['model_id']
    meta=read_json(modeldir/'manifest.json')
    if digest(modeldir/'voice.pth')!=meta['pth_sha256']: raise ValueError('El modelo cambió desde su importación.')
    index=str(modeldir/'voice.index') if meta.get('index') else ''
    if index and digest(index)!=meta['index']['sha256']: raise ValueError('El índice cambió desde su importación.')
    if job['device']=='cuda': check_gpu()
    config=inference_config(); config.device='cuda:0' if job['device']=='cuda' else 'cpu'
    config.x_pad,config.x_query,config.x_center,config.x_max=1,3,10,12
    torch.set_num_threads(4)
    if job['device']=='cuda': torch.cuda.reset_peak_memory_stats()
    converter=VoiceConverter(config)
    source=DATA/'audio'/f"{job['audio_id']}.wav"
    source_info=metrics(source)
    if source_info['seconds']>120: raise ValueError('Para comparar usa audios de hasta 120 segundos.')
    runs=[]
    for n in range(2):
        dest=DATA/'audio'/f"{job['outputs'][n]}.wav"
        start=time.perf_counter()
        converter.convert_audio(str(source),str(dest),str(modeldir/'voice.pth'),index,
                                pitch=0,f0_method='rmvpe',index_rate=job['index_rate'] if index else 0,
                                protect=.33,volume_envelope=1.,f0_autotune=False,proposed_pitch=False,
                                embedder_model='contentvec',export_format='WAV',formant_shifting=False)
        elapsed=time.perf_counter()-start
        info=metrics(dest)
        runs.append(dict(audio_id=job['outputs'][n],elapsed_s=elapsed,rtf=elapsed/source_info['seconds'],**info))
    return dict(model_id=job['model_id'],source_audio=job['audio_id'],device=job['device'],
                peak_cuda_mib=torch.cuda.max_memory_allocated()/2**20 if job['device']=='cuda' else None,
                pitch=0,autotune=False,formant_shift=False,index_rate=job['index_rate'] if index else 0,
                source=source_info,runs=runs,
                timing_note='Primera conversión incluye carga pth/contentvec/RMVPE; segunda con modelos en memoria. No incluye TTS ni ASR de BMO.')

def train(job):
    dataset=read_json(DATA/'datasets'/job['dataset_id']/'manifest.json')
    if dataset['train_seconds']<60: raise ValueError('Reúne al menos 60 s de entrenamiento; se recomiendan 10–20 min limpios y variados para un candidato serio.')
    if job['device']=='cuda': check_gpu(training=True)
    experiment='lab_'+job['experiment_id']
    exp=DATA/'experiments'/experiment
    core=[sys.executable,str(RUNTIME/'core.py')]
    def stage(args,required):
        print('ETAPA:',args[0],flush=True)
        subprocess.run(core+args,cwd=RUNTIME,check=True)
        if not required(): raise RuntimeError('La etapa no produjo los archivos esperados. Consulta el registro.')
    stage(['preprocess','--model-name',experiment,'--dataset-path',str(DATA/'datasets'/job['dataset_id']/'train'),
           '--sample-rate','32000','--cpu-cores','2','--cut-preprocess','Automatic','--chunk-len','3.0'],
          lambda: any((exp/'sliced_audios').glob('*.wav')))
    stage(['extract','--model-name',experiment,'--sample-rate','32000','--cpu-cores','2',
           '--gpu','0' if job['device']=='cuda' else '-','--f0-method','rmvpe','--embedder-model','contentvec','--include-mutes','0'],
          lambda: (exp/'filelist.txt').exists() and any((exp/'extracted').glob('*.npy')))
    # Logs de entrenamiento exclusivos y proyecto nuevo: no se reanuda ni sobrescribe otro modelo.
    stage(['train','--model-name',experiment,'--sample-rate','32000','--batch-size','1',
           '--gpu','0' if job['device']=='cuda' else '-', '--total-epoch',str(job['epochs']),
           '--save-every-epoch','5','--save-only-latest','--checkpointing','--vocoder','HiFi-GAN'],
          lambda: any(p for p in exp.glob('*.pth') if not p.name.startswith(('G_','D_'))))
    pths=sorted((p for p in exp.glob('*.pth') if not p.name.startswith(('G_','D_'))),key=lambda p:p.stat().st_mtime)
    indices=sorted(exp.glob('*.index'),key=lambda p:p.stat().st_mtime)
    modeljob=dict(model_id=uuid.uuid4().hex,pth=str(pths[-1]),index=str(indices[-1]) if indices else None,
                  name=job['name'],provenance=dataset['provenance']+' | entrenamiento local '+experiment)
    imported=import_model(modeljob)
    return dict(experiment=experiment,model=imported,dataset_id=job['dataset_id'],
                holdout_folder=str(DATA/'datasets'/job['dataset_id']/'holdout'),
                note='Entrenamiento terminado; calidad y autorización de integración aún pendientes.')

def main():
    request=Path(sys.argv[1]).resolve()
    job=read_json(request)
    os.chdir(RUNTIME); sys.path.insert(0,str(RUNTIME))
    operations={'import_model':import_model,'dataset':import_dataset,'infer':infer,'train':train,'audio':audio,
                'hardware':lambda j:hardware(),'inspect':lambda j:inspect_model(j['pth'],j.get('index'))}
    started=time.perf_counter()
    try:
        result=operations[job['operation']](job)
        write_json(request.with_name('result.json'),dict(ok=True,result=result,wall_s=time.perf_counter()-started))
    except Exception as error:
        import traceback
        traceback.print_exc()
        write_json(request.with_name('result.json'),dict(ok=False,error=str(error),wall_s=time.perf_counter()-started))
        sys.exit(1)

if __name__=='__main__': main()
