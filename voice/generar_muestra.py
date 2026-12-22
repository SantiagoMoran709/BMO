"""Prueba de clonación LOCAL con referencia del usuario; no sube audio."""
import argparse
import json
import os
from pathlib import Path
import time
import sys

PRIVATE = Path(os.environ['LOCALAPPDATA']) / 'BMO/private/voice'
os.environ.setdefault('HF_HOME', str(Path(os.environ['LOCALAPPDATA']) / 'BMO/models/huggingface'))
os.environ['HF_HUB_DISABLE_TELEMETRY'] = '1'
os.environ['DO_NOT_TRACK'] = '1'

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--text', default='¡Hola! Soy Bimo. ¿Qué aventura vamos a vivir hoy?')
    parser.add_argument('--reference', type=Path, default=PRIVATE / 'referencia-bmo.wav')
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--latam', action='store_true')
    args = parser.parse_args()
    import torch
    import soundfile as sf
    if args.latam:
        source=Path(os.environ['LOCALAPPDATA']) / 'BMO/voice-source-latam/chatterbox/src'
        sys.path.insert(0,str(source))
        from chatterbox.tts import ChatterboxTTS as SpeechModel
    else:
        from chatterbox.mtl_tts import ChatterboxMultilingualTTS as SpeechModel
    torch.set_num_threads(6)
    torch.set_num_interop_threads(2)
    torch.manual_seed(42)
    start = time.perf_counter()
    if args.latam:
        model = SpeechModel.from_local(PRIVATE / 'latam-model', device='cpu',
                                       t3_filename='t3_es_mx_latam.safetensors', s3gen_filename='s3gen_v3.pt')
    else:
        model = SpeechModel.from_pretrained(device='cpu')
    loaded = time.perf_counter()
    print('Modelo local cargado; generando muestra en español.', flush=True)
    with torch.inference_mode():
        wav = model.generate(args.text, language_id='es', audio_prompt_path=str(args.reference),
                             exaggeration=.25 if args.latam else .35,
                             cfg_weight=.5 if args.latam else .4, temperature=.55 if args.latam else .65)
    elapsed = time.perf_counter() - loaded
    args.output.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(args.output), wav.squeeze(0).cpu().numpy(), model.sr, subtype='PCM_16')
    seconds = wav.shape[-1] / model.sr
    report = {'engine': 'Chatterbox español latinoamericano V3' if args.latam else 'Chatterbox Multilingual V2', 'device': 'cpu',
              'load_s': loaded-start, 'generation_s': elapsed, 'audio_s': seconds,
              'realtime_factor': elapsed/seconds, 'sample_rate': model.sr,
              'reference': str(args.reference), 'text': args.text}
    args.output.with_suffix('.json').write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding='utf-8')
    print(json.dumps(report, ensure_ascii=True), flush=True)

if __name__ == '__main__':
    main()
