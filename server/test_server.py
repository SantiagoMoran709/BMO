import json
import threading
import unittest
import urllib.error
import urllib.request
from unittest.mock import patch
from bmo_server import Server, validate_messages

class BridgeTests(unittest.TestCase):
    def setUp(self):
        self.server = Server(0, 'a' * 48)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.base = 'http://127.0.0.1:' + str(self.server.server_port)

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def call(self, path, body=None, auth=True):
        headers = {'Content-Type': 'application/json'}
        if auth:
            headers['Authorization'] = 'Bearer ' + 'a' * 48
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(self.base + path, data=data, headers=headers)
        try:
            with urllib.request.urlopen(req) as r:
                return r.status, json.load(r)
        except urllib.error.HTTPError as e:
            with e:
                return e.code, json.load(e)

    def test_auth_required_for_health_and_chat(self):
        self.assertEqual(self.call('/health', auth=False)[0], 401)
        self.assertEqual(self.call('/context', auth=False)[0], 401)
        with patch('bmo_server.snapshot',return_value={'kind':'programming','source':'foreground_process'}):
            self.assertEqual(self.call('/context'),(200,{'kind':'programming','source':'foreground_process'}))
        for _ in range(5):
            self.assertEqual(self.call('/chat', {}, auth=False)[0], 401)

    def test_reject_system_injection_and_oversized_text(self):
        for messages in ([{'role': 'system', 'content': 'x'}],
                         [{'role': 'user', 'content': 'x' * 2001}]):
            self.assertEqual(self.call('/chat', {'messages': messages})[0], 400)

    def test_no_execution_endpoint(self):
        self.assertEqual(self.call('/execute', {'command': 'calc.exe'})[0], 404)

    def test_speech_auth_limits_and_failure(self):
        self.assertEqual(self.call('/speech', {'text': 'Hola'}, auth=False)[0], 401)
        self.assertEqual(self.call('/speech', {'text': 'x' * 501})[0], 400)
        with patch.object(self.server.voice, 'generate', side_effect=RuntimeError('unavailable')):
            self.assertEqual(self.call('/speech', {'text': 'Hola'})[0], 503)

    def test_warmup_is_authenticated(self):
        self.assertEqual(self.call('/warmup', {}, auth=False)[0], 401)
        with patch.object(self.server.voice, 'load') as load, patch('bmo_server.warm_ollama'):
            self.assertEqual(self.call('/warmup', {})[0], 200)
            load.assert_called_once()

    def test_speech_returns_binary_audio(self):
        audio = b'RIFF' + b'example-audio'
        request = urllib.request.Request(self.base + '/speech', data=b'{"text":"Hola"}',
                                        headers={'Content-Type': 'application/json',
                                                 'Authorization': 'Bearer ' + 'a' * 48})
        with patch.object(self.server.voice, 'generate', return_value=audio):
            with urllib.request.urlopen(request) as response:
                self.assertEqual(response.headers['Content-Type'], 'audio/wav')
                self.assertEqual(response.read(), audio)

    def test_real_http_flow_and_upstream_error(self):
        body = {'messages': [{'role': 'user', 'content': 'Hola'}]}
        with patch('bmo_server.ollama', return_value={'reply': 'Hola', 'truncated': False}):
            self.assertEqual(self.call('/chat', body), (200, {'reply': 'Hola', 'truncated': False}))
        with patch('bmo_server.ollama', side_effect=OSError('offline')):
            self.assertEqual(self.call('/chat', body)[0], 503)

    def test_busy_and_unicode(self):
        self.assertEqual(validate_messages([{'role': 'user', 'content': '¿Qué tal?'}])[0]['content'], '¿Qué tal?')
        self.server.inference.acquire()
        try:
            self.assertEqual(self.call('/chat', {'messages': [{'role': 'user', 'content': 'Hola'}]})[0], 429)
        finally:
            self.server.inference.release()

if __name__ == '__main__':
    unittest.main()
