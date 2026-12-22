"""Preparación solo para síntesis: el texto visible mantiene su ortografía."""
import re
import unicodedata

def latin_pronunciation(text):
    text = ''.join(c for c in text if unicodedata.category(c) != 'So')
    text = re.sub(r'[*_#`]', '', text).replace('BMO', 'Bimo')
    # Explicit seseo prevents the Castilian /theta/ realization in the synthesizer.
    text = re.sub(r'[zZ]', lambda m: 'S' if m.group().isupper() else 's', text)
    text = re.sub(r'[cC](?=[eéiíEÉIÍ])', lambda m: 'S' if m.group().isupper() else 's', text)
    return text

def soften_audio(audio, sample_rate):
    import numpy as np
    from scipy import signal
    wave = np.asarray(audio, dtype=np.float32)
    # A gentle high shelf reduction, without changing pitch or duration.
    low = signal.sosfilt(signal.butter(2, 3400, fs=sample_rate, output='sos'), wave)
    wave = .76 * wave + .24 * low
    alpha = np.exp(-1 / (.025 * sample_rate))
    envelope = np.sqrt(signal.lfilter([1-alpha], [1, -alpha], wave * wave) + 1e-9)
    gain = np.minimum(1.0, np.maximum(envelope / .18, 1e-5) ** (1/1.3 - 1))
    return (wave * gain * .96).astype(np.float32)

def small_robot_audio(audio, sample_rate):
    """Matiz infantil discreto: medio semitono, sin distorsión ni efecto metálico.

    El remuestreo acorta aproximadamente un 2.8 % la duración. Se mantiene la
    frecuencia de salida; no se ralentiza la conversación ni se añade un vocoder.
    """
    from fractions import Fraction
    import numpy as np
    from scipy.signal import resample_poly
    ratio = Fraction(2 ** (-.5 / 12)).limit_denominator(1000)
    wave = resample_poly(np.asarray(audio, dtype=np.float32), ratio.numerator, ratio.denominator)
    return soften_audio(wave, sample_rate)
