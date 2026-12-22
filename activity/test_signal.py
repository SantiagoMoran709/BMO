import io
import unittest
import numpy as np
from PIL import Image
from activity.audio_features import Analyzer
from activity.artwork import normalize

class SignalTests(unittest.TestCase):
    def test_silence_and_real_frequency_bands(self):
        analyzer=Analyzer();silence=analyzer.analyze(np.zeros(2400),48000,0)
        self.assertTrue(silence['silence']);self.assertFalse(silence['beat'])
        t=np.arange(2400)/48000
        bass=Analyzer().analyze(.25*np.sin(2*np.pi*80*t),48000,1)
        high=Analyzer().analyze(.25*np.sin(2*np.pi*5000*t),48000,1)
        self.assertGreater(bass['bass'],bass['treble']*10)
        self.assertGreater(high['treble'],high['bass']*10)
    def test_artwork_normalization_size_and_palette(self):
        image=Image.new('RGB',(1200,600),(20,140,220));out=io.BytesIO();image.save(out,format='PNG')
        result=normalize(out.getvalue());normalized=Image.open(io.BytesIO(result['bytes']))
        self.assertEqual(normalized.size,(512,256));self.assertEqual(len(result['id']),64)
        self.assertLess(len(result['bytes']),400000);self.assertTrue(result['palette'])
        with self.assertRaises(Exception):normalize(b'not an image')

if __name__=='__main__':unittest.main()
