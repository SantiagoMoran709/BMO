import unittest
from activity.telemetry import editor_metadata

class EditorMetadataChecks(unittest.TestCase):
    def test_known_window_title(self):
        result=editor_metadata('code.exe','main.py - Proyecto BMO - Visual Studio Code')
        self.assertEqual((result['project'],result['language']),('Proyecto BMO','Python'))
    def test_welcome_and_unknown(self):
        result=editor_metadata('studio64.exe','Welcome to Android Studio')
        self.assertIsNone(result['project']);self.assertIsNone(result['language'])
        self.assertIsNone(editor_metadata('code.exe','archivo.xyz - Carpeta - Visual Studio Code')['language'])
    def test_unsaved_file(self):
        self.assertEqual(editor_metadata('code.exe','● BmoFace.java - BMO - Visual Studio Code')['language'],'Java')

if __name__=='__main__':unittest.main()
