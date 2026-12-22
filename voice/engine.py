"""Síntesis local con CUDA cuando está disponible y alternativa CPU."""
import io
import os
from pathlib import Path
import threading
import sys
from .pronunciation import latin_pronunciation, soften_audio
from .phrases import FIXED_PHRASES

PRIVATE = Path(os.environ['LOCALAPPDATA']) / 'BMO/private/voice'
REFERENCE = 'voz-base-android.wav'
GREETING = 'saludo-bmo-companero-curioso-v1.wav'
EXAGGERATION = .4
CFG_WEIGHT = .4
TEMPERATURE = .6

class VoiceEngine:
    def __init__(self):
        self.model = None
        self.lock = threading.Lock()
        self.device = 'sin cargar'
        self.cpu_rng_state = None
        self.cuda_rng_state = None
        greeting = PRIVATE / GREETING
        self.greeting = greeting.read_bytes() if greeting.exists() else None
        self.fixed_audio={text:(PRIVATE/name).read_bytes() for text,name in FIXED_PHRASES.items() if (PRIVATE/name).exists()}

    def load(self):
        if self.model is not None:
            return
        os.environ.setdefault('HF_HOME', str(Path(os.environ['LOCALAPPDATA']) / 'BMO/models/huggingface'))
        os.environ['HF_HUB_DISABLE_TELEMETRY'] = '1'
        os.environ['DO_NOT_TRACK'] = '1'
        os.environ['HF_HUB_OFFLINE'] = '1'
        os.environ['TRANSFORMERS_OFFLINE'] = '1'
        import torch
        source=Path(os.environ['LOCALAPPDATA']) / 'BMO/voice-source-latam/chatterbox/src'
        sys.path.insert(0,str(source))
        from chatterbox.tts import ChatterboxTTS
        torch.set_num_threads(4)
        # Igual que la muestra aprobada: semilla antes de construir/cargar el modelo.
        torch.manual_seed(17)
        model = ChatterboxTTS.from_local(PRIVATE / 'latam-model', device='cpu',
                                             t3_filename='t3_es_mx_latam.safetensors', s3gen_filename='s3gen_v3.pt')
        model.prepare_conditionals(str(PRIVATE / REFERENCE), exaggeration=EXAGGERATION)
        if torch.cuda.is_available():
            from .gpu_runtime import enable_gpu
            model=enable_gpu(model,steps=20,acoustic_on_gpu=True)
            self.device='CUDA: T3 FP16, audio FP32, 20 pasos'
        else:
            self.device='CPU'
        self.cpu_rng_state = torch.get_rng_state()
        self.cuda_rng_state = torch.cuda.get_rng_state_all() if torch.cuda.is_available() else None
        # Preparar kernels y decodificador antes de que llegue la primera pregunta.
        # generate() restaura los estados anteriores: no cambia el muestreo aprobado.
        with torch.inference_mode():
            model.generate('Estoy listo.',language_id='es',exaggeration=EXAGGERATION,
                           cfg_weight=CFG_WEIGHT,temperature=TEMPERATURE)
        self.model=model

    def generate(self, text):
        original=text.strip()
        if original in self.fixed_audio: return self.fixed_audio[original]
        if text == '¡Aquí estoy! Te escucho.' and self.greeting is not None:
            return self.greeting
        if not self.lock.acquire(blocking=False):
            raise BlockingIOError('La voz está ocupada.')
        try:
            self.load()
            import torch
            import soundfile as sf
            # Remove visual markdown/emoji rather than reading punctuation aloud.
            text = latin_pronunciation(text)
            if text == '¡Aquí estoy! Te escucho.' and self.greeting is not None:
                return self.greeting
            with torch.inference_mode():
                # Repetir el estado posterior a la carga mantiene el perfil de la muestra.
                torch.set_rng_state(self.cpu_rng_state)
                if self.cuda_rng_state is not None:
                    torch.cuda.set_rng_state_all(self.cuda_rng_state)
                wav = self.model.generate(text, language_id='es', exaggeration=EXAGGERATION,
                                          cfg_weight=CFG_WEIGHT, temperature=TEMPERATURE)
            output = io.BytesIO()
            samples=soften_audio(wav.squeeze(0).cpu().numpy(),self.model.sr)
            sf.write(output, samples, self.model.sr, format='WAV', subtype='PCM_16')
            audio = output.getvalue()
            if len(audio) > 4_000_000:
                raise ValueError('Audio demasiado largo.')
            # Solo frases predefinidas; nunca se persiste audio de conversación.
            if original in FIXED_PHRASES:
                self.fixed_audio[original]=audio
                path=PRIVATE/FIXED_PHRASES[original]
                try:
                    temp=path.with_suffix('.tmp');temp.write_bytes(audio);temp.replace(path)
                except OSError: pass
            if text == '¡Aquí estoy! Te escucho.':
                self.greeting = audio
            return audio
        finally:
            self.lock.release()
