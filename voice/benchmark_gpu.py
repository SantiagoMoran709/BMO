import json
import os
from pathlib import Path
import sys
import time
os.environ['HF_HUB_DISABLE_TELEMETRY']='1'
os.environ['HF_HUB_OFFLINE']='1'
os.environ['TRANSFORMERS_OFFLINE']='1'
os.environ['HF_HOME']=str(Path(os.environ['LOCALAPPDATA'])/'BMO/models/huggingface')
base=Path(os.environ['LOCALAPPDATA'])/'BMO'
sys.path.insert(0,str(base/'voice-source-latam/chatterbox/src'))
from chatterbox.tts import ChatterboxTTS
import torch
import soundfile as sf
from gpu_runtime import enable_gpu
from pronunciation import latin_pronunciation,soften_audio

torch.set_num_threads(4)
torch.set_num_interop_threads(2)
start=time.perf_counter()
print('GPU:',torch.cuda.get_device_name(),flush=True)
model=ChatterboxTTS.from_local(base/'private/voice/latam-model','cpu',
                             t3_filename='t3_es_mx_latam.safetensors',s3gen_filename='s3gen_v3.pt')
model.prepare_conditionals(str(base/'private/voice/referencia-bmo-limpia.wav'),exaggeration=.25)
hybrid='--hybrid' in sys.argv
model=enable_gpu(model,steps=20,acoustic_on_gpu=not hybrid)
torch.cuda.synchronize()
report={'mode':'T3 CUDA + acoustic CPU' if hybrid else 'T3 FP16 CUDA + acoustic FP32 CUDA',
        'flow_steps':20,'load_s':time.perf_counter()-start,'gpu':torch.cuda.get_device_name(),'runs':[]}
print('Modelo preparado.',flush=True)
out=Path(__file__).resolve().parents[1]/'outputs'
for index in range(2):
    torch.manual_seed(42)
    torch.cuda.reset_peak_memory_stats()
    started=time.perf_counter()
    with torch.inference_mode():
        wav=model.generate(latin_pronunciation('Hola, soy Bimo. Gracias por estar aquí. ¿Cómo estás? ¿Jugamos un ratito?'),
                           language_id='es',exaggeration=.25,cfg_weight=.5,temperature=.55)
    torch.cuda.synchronize()
    elapsed=time.perf_counter()-started
    samples=soften_audio(wav.squeeze(0).numpy(),model.sr)
    name=('bmo-hibrida-calidad20' if hybrid else 'bmo-gpu-calidad20')+('-caliente' if index else '')
    sf.write(out/(name+'.wav'),samples,model.sr,subtype='PCM_16')
    data={'generation_s':elapsed,'audio_s':len(samples)/model.sr,
          'peak_allocated_mib':torch.cuda.max_memory_allocated()/1024**2,
          'peak_reserved_mib':torch.cuda.max_memory_reserved()/1024**2}
    report['runs'].append(data)
    print(json.dumps(data),flush=True)
(out/('benchmark-voz-hibrida.json' if hybrid else 'benchmark-voz-gpu.json')).write_text(json.dumps(report,indent=2),encoding='utf-8')
