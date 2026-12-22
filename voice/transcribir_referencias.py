"""Transcribe referencias localmente para elegir fragmentos sin otras voces."""
import json
import os
from pathlib import Path
from faster_whisper import WhisperModel

base = Path(os.environ['LOCALAPPDATA']) / 'BMO'
os.environ['HF_HUB_DISABLE_TELEMETRY'] = '1'
model = WhisperModel('base', device='cpu', compute_type='int8', cpu_threads=4,
                     download_root=str(base / 'models/whisper'))
results = []
for index in (1, 2, 3):
    segments, info = model.transcribe(str(base / f'private/voice/video-nuevo-{index}.wav'),
                                      language='es', beam_size=5, word_timestamps=True,
                                      condition_on_previous_text=False)
    data = {'video': index, 'segments': []}
    for segment in segments:
        item = {'start': segment.start, 'end': segment.end, 'text': segment.text,
                'words': [{'start': w.start, 'end': w.end, 'word': w.word} for w in segment.words]}
        data['segments'].append(item)
        print(json.dumps({'video': index, **item}, ensure_ascii=True), flush=True)
    results.append(data)
(base / 'private/voice/transcripciones-videos-nuevos.json').write_text(
    json.dumps(results, indent=2, ensure_ascii=False), encoding='utf-8')
