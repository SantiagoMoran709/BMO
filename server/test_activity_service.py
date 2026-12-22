import hashlib
import base64
import json
import threading
import unittest
import urllib.request
import urllib.error
from server.activity_service import ActivityService
from server.browser_media import validate
from bmo_server import Server

class ActivityTests(unittest.TestCase):
    def test_latest_snapshot_expiry_and_separate_diagnostic(self):
        hub=ActivityService();hub.ingest({'type':'state','primary':{'kind':'music'},'sessions':[{'title':'fixture'}]})
        self.assertTrue(hub.snapshot()['connected']);self.assertNotIn('sessions',hub.snapshot())
        self.assertEqual(len(hub.snapshot(True)['sessions']),1)
        hub.updated-=4;self.assertFalse(hub.snapshot()['connected']);self.assertEqual(hub.snapshot()['primary'],{})
    def test_artwork_is_addressed_by_content_and_bounded(self):
        hub=ActivityService()
        for i in range(26):
            raw=b'\xff\xd8fixture'+bytes([i]);key=hashlib.sha256(raw).hexdigest()
            hub.ingest({'type':'art','id':key,'data':base64.b64encode(raw).decode()})
        self.assertEqual(len(hub.art),24)
        with self.assertRaises(ValueError):hub.ingest({'type':'art','id':'a'*64,'data':base64.b64encode(b'not-an-image').decode()})
    def test_browser_origin_and_artwork_validation(self):
        valid={'url':'https://music.youtube.com/watch','title':'fixture','artist':'fixture','state':'playing','artwork':'https://i.ytimg.com/vi/test/hqdefault.jpg'}
        self.assertEqual(validate(valid)['kind'],'music')
        self.assertEqual(validate(dict(valid,url='https://www.youtube.com/watch'))['kind'],'video')
        self.assertEqual(validate(dict(valid,url='https://www.youtube.com/watch',genre='Music'))['kind'],'music')
        for change in ({'url':'https://evil.example/'},{'url':'http://youtube.com/'},{'artwork':'http://127.0.0.1/private'},{'artwork':'https://i.ytimg.com.evil.example/image'},{'title':'x'*501},{'state':'invented'}):
            with self.assertRaises(ValueError):validate(dict(valid,**change))
    def test_http_stream_and_art_require_auth_and_send_real_provider_state(self):
        server=Server(0,'t'*48);threading.Thread(target=server.serve_forever,daemon=True).start()
        url='http://127.0.0.1:'+str(server.server_port)
        try:
            for path in ('/activity/stream','/activity/status','/activity/art/'+'a'*64):
                with self.assertRaises(urllib.error.HTTPError) as error:urllib.request.urlopen(url+path)
                self.assertEqual(error.exception.code,401);error.exception.close()
            server.activity.ingest({'type':'state','primary':{'kind':'music','title':'TEST FIXTURE'},'event':'MEDIA_STARTED','event_id':1})
            request=urllib.request.Request(url+'/activity/stream',headers={'Authorization':'Bearer '+'t'*48})
            with urllib.request.urlopen(request,timeout=3) as response:
                value=json.loads(response.readline());self.assertEqual(value['primary']['title'],'TEST FIXTURE');self.assertTrue(value['connected'])
            self.assertIsNone(server.activity.process) # NingÃºn capturador ni aplicaciÃ³n externa durante un test unitario.
        finally:server.shutdown();server.server_close()

if __name__=='__main__':unittest.main()
