"""Recortes reproducibles de los tres videos, sin alterar los originales."""
import hashlib
import json
import os
from pathlib import Path
import numpy as np
from scipy import signal
import soundfile as sf

private = Path(os.environ['LOCALAPPDATA']) / 'BMO/private/voice'
sr = 24000
clips = {}
manifest = []
# Evitar música final y la parte más angustiada del segundo clip.
for index, start, end in [(1, 0., 6.5), (2, .2, 9.4), (3, 0., 6.4)]:
    source = private / f'separada-nuevos/video-nuevo-{index}-estereo_(Vocals)_UVR-MDX-NET-Voc_FT.wav'
    wave, source_sr = sf.read(source, dtype='float32', always_2d=True)
    wave = wave[round(start*source_sr):round(end*source_sr)].mean(axis=1)
    wave = signal.resample_poly(wave, 80, 147)
    assert source_sr == 44100
    wave = signal.sosfilt(signal.butter(2, 70, fs=sr, btype='highpass', output='sos'), wave)
    rms = np.sqrt(np.mean(wave**2))
    wave *= min(.12 / max(rms, 1e-6), .9 / max(np.max(np.abs(wave)), 1e-6))
    fade = round(.008*sr)
    wave[:fade] *= np.linspace(0, 1, fade)
    wave[-fade:] *= np.linspace(1, 0, fade)
    clips[index] = wave
    destination = private / f'referencia-nueva-{index}.wav'
    sf.write(destination, wave, sr, subtype='PCM_16')
    manifest.append(dict(video=index, start_s=start, end_s=end, output=destination.name,
                         sha256=hashlib.sha256(destination.read_bytes()).hexdigest()))
silence = np.zeros(round(.15*sr))
for version, order in [(1, [3,1,2]), (2, [2,3,1])]:
    combined = np.concatenate([part for i in order for part in (clips[i],silence)][:-1])
    output = private / f'referencia-bmo-3videos-v{version}.wav'
    sf.write(output, combined, sr, subtype='PCM_16')
    manifest.append(dict(output=output.name, order=order, duration_s=len(combined)/sr,
                         sha256=hashlib.sha256(output.read_bytes()).hexdigest()))
(private / 'referencias-3videos-manifest.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
print(json.dumps(manifest), flush=True)
