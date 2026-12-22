"""Propuesta de voz propia: referencia sintética local, sin audios del personaje."""
import json
import os
from pathlib import Path
import sys
import time

ROOT=Path(__file__).resolve().parents[1]
BASE=Path(os.environ['LOCALAPPDATA'])/'BMO'
os.environ.update(HF_HUB_OFFLINE='1',TRANSFORMERS_OFFLINE='1',HF_HUB_DISABLE_TELEMETRY='1',
                  DO_NOT_TRACK='1',HF_HOME=str(BASE/'models/huggingface'))
sys.path.insert(0,str(ROOT))
sys.path.insert(0,str(BASE/'voice-source-latam/chatterbox/src'))

def main():
    import torch
    import soundfile as sf
    import numpy as np
    from chatterbox.tts import ChatterboxTTS
    from voice.gpu_runtime import enable_gpu
    from voice.pronunciation import latin_pronunciation,soften_audio
    torch.set_num_threads(4)
    torch.manual_seed(17)
    start=time.perf_counter()
    model=ChatterboxTTS.from_local(BASE/'private/voice/latam-model',device='cpu',
        t3_filename='t3_es_mx_latam.safetensors',s3gen_filename='s3gen_v3.pt')
    reference=BASE/'private/voice/voz-base-android.wav'
    model.prepare_conditionals(str(reference),exaggeration=.4)
    if torch.cuda.is_available(): model=enable_gpu(model,steps=20,acoustic_on_gpu=True)
    loaded=time.perf_counter()
    text='Hola, soy Bimo. ¿Qué hacemos hoy? Yo tengo una idea... pero primero quiero escuchar la tuya.'
    with torch.inference_mode():
        wav=model.generate(latin_pronunciation(text),language_id='es',exaggeration=.4,cfg_weight=.4,temperature=.6)
    generated=time.perf_counter()
    audio=soften_audio(wav.squeeze(0).cpu().numpy(),model.sr)
    output=ROOT/'outputs/bmo-companero-curioso-v1.wav'
    sf.write(output,audio,model.sr,subtype='PCM_16')
    report=dict(proposal='Voz propia de compañero curioso; no réplica del personaje',
        reference='TTS offline Android es-US generado anteriormente con una frase fija',
        character_recordings_used=False,pitch_shift_semitones=0,speed_change=False,
        seed=17,exaggeration=.4,cfg_weight=.4,temperature=.6,text=text,
        load_s=loaded-start,generation_s=generated-loaded,audio_s=len(audio)/model.sr,
        sample_rate=model.sr,peak=float(np.max(np.abs(audio))),output=str(output),
        integrated_into_bmo=False)
    output.with_suffix('.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(report,ensure_ascii=True),flush=True)

if __name__=='__main__': main()
