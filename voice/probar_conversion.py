"""Conversión local: conserva la articulación es-US de Android, cambia el timbre."""
import json
import os
from pathlib import Path
import sys
import time

os.environ['HF_HUB_DISABLE_TELEMETRY']='1'
os.environ['HF_HUB_OFFLINE']='1'
os.environ['TRANSFORMERS_OFFLINE']='1'
os.environ['HF_HOME']=str(Path(os.environ['LOCALAPPDATA'])/'BMO/models/huggingface')
root=Path(os.environ['LOCALAPPDATA'])/'BMO'
sys.path.insert(0,str(root/'voice-source-latam/chatterbox/src'))
import torch
import soundfile as sf
from chatterbox.vc import ChatterboxVC
from chatterbox.models.s3gen import S3Gen

torch.set_num_threads(6)
torch.set_num_interop_threads(2)
torch.manual_seed(42)
started=time.perf_counter()
s3gen=S3Gen()
keys=s3gen.load_state_dict(torch.load(root/'private/voice/latam-model/s3gen_v3.pt',
                                    map_location='cpu',weights_only=True),strict=False)
s3gen.eval()
model=ChatterboxVC(s3gen,'cpu')
loaded=time.perf_counter()
print('Conversor local cargado.',flush=True)
wav=model.generate(str(root/'private/voice/voz-base-android.wav'),
                   target_voice_path=str(root/'private/voice/referencia-bmo-limpia.wav'))
elapsed=time.perf_counter()-loaded
output=Path(__file__).resolve().parents[1]/'outputs/bmo-voz-conversion-latina.wav'
sf.write(output,wav.squeeze(0).numpy(),model.sr,subtype='PCM_16')
report={'mode':'voice conversion','source':'Android es-US local; fixed synthetic phrase',
        'reference':'reference with vocal separation','load_s':loaded-started,
        'generation_s':elapsed,'audio_s':wav.shape[-1]/model.sr,
        'missing_keys':len(keys.missing_keys),'unexpected_keys':len(keys.unexpected_keys)}
output.with_suffix('.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
print(json.dumps(report),flush=True)
