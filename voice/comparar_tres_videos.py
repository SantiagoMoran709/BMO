"""Compara referencias nuevas en CUDA y registra métricas, sin cambiar el perfil activo."""
import json
from pathlib import Path
import sys
import time
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from voice.engine import VoiceEngine, PRIVATE
from voice.pronunciation import latin_pronunciation, soften_audio

def main():
    engine = VoiceEngine()
    engine.load()
    import numpy as np
    import torch
    import soundfile as sf
    from scipy.signal import resample_poly
    def embedding(path):
        audio, sr = sf.read(path, dtype='float32')
        if audio.ndim == 2:
            audio = audio.mean(axis=1)
        import math
        divisor = math.gcd(sr,16000)
        audio = resample_poly(audio,16000//divisor,sr//divisor)
        return engine.model.ve.embeds_from_wavs([audio],sample_rate=16000).mean(axis=0)
    anchors = [embedding(PRIVATE/f'referencia-nueva-{i}.wav') for i in (1,2,3)]
    text = 'Estoy aquí contigo. Cuéntame, ¿cómo te fue hoy?'
    reports = []
    for name, reference, exaggeration, cfg in [
        ('bmo-tres-videos-neutro', 'referencia-bmo-3videos-v1.wav', .25, .3),
        ('bmo-video-reflexivo', 'referencia-nueva-2.wav', .2, .25),
    ]:
        engine.model.prepare_conditionals(str(PRIVATE/reference), exaggeration=exaggeration)
        torch.manual_seed(42)
        started = time.perf_counter()
        with torch.inference_mode():
            wav = engine.model.generate(latin_pronunciation(text),language_id='es',
                                       exaggeration=exaggeration,cfg_weight=cfg,temperature=.55)
        elapsed = time.perf_counter()-started
        audio = soften_audio(wav.squeeze(0).cpu().numpy(),engine.model.sr)
        output = ROOT/'outputs'/f'{name}.wav'
        sf.write(output,audio,engine.model.sr,subtype='PCM_16')
        vector = embedding(output)
        similarities = [float(np.dot(vector,anchor)/(np.linalg.norm(vector)*np.linalg.norm(anchor))) for anchor in anchors]
        report = dict(output=output.name,reference=reference,exaggeration=exaggeration,
                      cfg_weight=cfg,temperature=.55,text=text,generation_s=elapsed,
                      audio_s=len(audio)/engine.model.sr,peak=float(np.max(np.abs(audio))),
                      speaker_embedding_cosine=similarities,
                      note='La similitud de embedding no acredita semejanza perceptiva ni identidad exacta.')
        reports.append(report)
        print(json.dumps(report,ensure_ascii=True),flush=True)
    baseline = embedding(ROOT/'outputs/bmo-video-natural.wav')
    reports.append(dict(baseline='bmo-video-natural.wav',speaker_embedding_cosine=[
        float(np.dot(baseline,a)/(np.linalg.norm(baseline)*np.linalg.norm(a))) for a in anchors]))
    (ROOT/'outputs/comparacion-tres-videos.json').write_text(json.dumps(reports,indent=2,ensure_ascii=False),encoding='utf-8')

if __name__ == '__main__':
    main()
