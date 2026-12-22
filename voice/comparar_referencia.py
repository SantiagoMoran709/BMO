"""Comparación reproducible con la voz extraída del video del usuario."""
import json
import os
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
    import torch
    import soundfile as sf
    text = 'Hola, soy Bimo. ¿Cómo estás? ¿Jugamos un ratito?'
    reports = []
    for name, exaggeration, cfg in [('video-natural', .15, .2), ('video-expresiva', .35, .3)]:
        engine.model.prepare_conditionals(str(PRIVATE / 'referencia-bmo-limpia.wav'), exaggeration=exaggeration)
        engine.model.conds.t3 = engine.model.conds.t3.to(device='cuda')
        for key, value in engine.model.conds.gen.items():
            if torch.is_tensor(value):
                engine.model.conds.gen[key] = value.to('cuda')
        torch.manual_seed(42)
        start = time.perf_counter()
        with torch.inference_mode():
            wav = engine.model.generate(latin_pronunciation(text), language_id='es',
                                       exaggeration=exaggeration, cfg_weight=cfg, temperature=.55)
        audio = soften_audio(wav.squeeze(0).cpu().numpy(), engine.model.sr)
        output = ROOT / 'outputs' / ('bmo-' + name + '.wav')
        sf.write(output, audio, engine.model.sr, subtype='PCM_16')
        report = dict(output=str(output), generation_s=time.perf_counter()-start,
                      audio_s=len(audio)/engine.model.sr, exaggeration=exaggeration,
                      cfg_weight=cfg, reference=str(PRIVATE / 'referencia-bmo-limpia.wav'))
        reports.append(report)
        print(json.dumps(report), flush=True)
    (ROOT / 'outputs/comparacion-video.json').write_text(json.dumps(reports, indent=2), encoding='utf-8')

if __name__ == '__main__':
    main()
