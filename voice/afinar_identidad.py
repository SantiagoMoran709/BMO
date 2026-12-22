"""Barrido acotado de referencia/entonación; preserva los perfiles anteriores."""
import json
import sys
import time
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT))
from voice.engine import VoiceEngine,PRIVATE
from voice.pronunciation import latin_pronunciation,soften_audio,small_robot_audio

def main():
    import torch
    import soundfile as sf
    import numpy as np
    from scipy.signal import resample_poly
    import math
    engine=VoiceEngine()
    engine.load()
    def embedding(path):
        y,sr=sf.read(path,dtype='float32')
        if y.ndim==2: y=y.mean(axis=1)
        divisor=math.gcd(sr,16000)
        y=resample_poly(y,16000//divisor,sr//divisor)
        vector=engine.model.ve.embeds_from_wavs([y],sample_rate=16000).mean(axis=0)
        return vector/np.linalg.norm(vector)
    anchors=[embedding(PRIVATE/f'referencia-nueva-{i}.wav') for i in (1,2,3)]
    reports=[]
    text='Estoy aquí contigo. Cuéntame, ¿cómo te fue hoy?'
    fine='--fino' in sys.argv
    configurations=[
        ('bmo-identidad-suave','referencia-nueva-2.wav',.35,.35,.55),
        ('bmo-identidad-expresiva','referencia-nueva-2.wav',.5,.4,.55),
        ('bmo-identidad-ligera','referencia-nueva-1.wav',.35,.35,.55),
    ] if not fine else [
        ('bmo-identidad-fina','referencia-bmo-3videos-v2.wav',.28,.35,.5),
        ('bmo-identidad-estable','referencia-bmo-3videos-v2.wav',.28,.4,.45),
    ]
    for name,reference,exaggeration,cfg,temperature in configurations:
        engine.model.prepare_conditionals(str(PRIVATE/reference),exaggeration=exaggeration)
        torch.manual_seed(42)
        start=time.perf_counter()
        with torch.inference_mode():
            wave=engine.model.generate(latin_pronunciation(text),language_id='es',
                                      exaggeration=exaggeration,cfg_weight=cfg,temperature=temperature)
        elapsed=time.perf_counter()-start
        audio=(small_robot_audio if fine else soften_audio)(wave.squeeze(0).cpu().numpy(),engine.model.sr)
        path=ROOT/'outputs'/f'{name}.wav'
        sf.write(path,audio,engine.model.sr,subtype='PCM_16')
        vector=embedding(path)
        similarities=[float(vector@anchor) for anchor in anchors]
        row=dict(name=name,reference=reference,exaggeration=exaggeration,cfg=cfg,temperature=temperature,
                 generation_s=elapsed,audio_s=len(audio)/engine.model.sr,
                 cosine=similarities,mean_cosine=float(np.mean(similarities)),pitch_shift=.5 if fine else 0)
        reports.append(row)
        print(json.dumps(row),flush=True)
    for name in ['bmo-robot-pequeno','bmo-latino-neutro-3videos']:
        vector=embedding(ROOT/'outputs'/f'{name}.wav')
        scores=[float(vector@anchor) for anchor in anchors]
        reports.append(dict(baseline=name,cosine=scores,mean_cosine=float(np.mean(scores))))
    (ROOT/'qa'/('afinacion-identidad-fina.json' if fine else 'afinacion-identidad.json')).write_text(json.dumps(reports,indent=2),encoding='utf-8')

if __name__=='__main__':
    main()
