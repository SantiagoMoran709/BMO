import unittest
from unittest.mock import patch
from pathlib import Path
import uuid
from voice import engine

class FixedAudioTests(unittest.TestCase):
    def setUp(self):
        self.folder=Path(__file__).resolve().parents[1]/'qa/build'/('cache-'+uuid.uuid4().hex)
        self.folder.mkdir(parents=True)
    def test_predefined_audio_can_be_read_without_loading_model(self):
        (self.folder/'bien-companero-curioso-v1.wav').write_bytes(b'RIFFfixed')
        with patch.object(engine,'PRIVATE',self.folder): voice=engine.VoiceEngine()
        with patch.object(voice,'load',side_effect=AssertionError('No cargar modelo')):
            self.assertEqual(voice.generate('Estoy bien, gracias por preguntar.'),b'RIFFfixed')
    def test_unlisted_files_are_not_conversation_cache(self):
        (self.folder/'conversacion.wav').write_bytes(b'RIFFnotallowed')
        with patch.object(engine,'PRIVATE',self.folder): voice=engine.VoiceEngine()
        self.assertEqual(voice.fixed_audio,{})
        with patch.object(voice,'load',side_effect=RuntimeError('no disponible')):
            with self.assertRaises(RuntimeError):voice.generate('Texto de conversación de prueba.')
        self.assertEqual(len(list(self.folder.iterdir())),1)

if __name__=='__main__':unittest.main()
