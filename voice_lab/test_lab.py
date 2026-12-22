import io
import json
import os
from pathlib import Path
import pickle
import threading
import unittest
import urllib.request
import urllib.error
import uuid
import time

os.environ['BMO_RVC_LAB_DATA']=str(Path(os.environ['LOCALAPPDATA'])/'BMO/rvc-lab/test-data'/uuid.uuid4().hex)
from voice_lab import server
from voice_lab.common import DATA,initialize,identifier

class ApiTests(unittest.TestCase):
    def setUp(self):
        initialize(); self.server=server.Lab(0)
        self.thread=threading.Thread(target=self.server.serve_forever,daemon=True); self.thread.start()
        self.url='http://127.0.0.1:'+str(self.server.server_port)
    def tearDown(self): self.server.shutdown(); self.server.server_close()
    def call(self,path,body=None,auth=True,origin=None):
        headers={'Content-Type':'application/json'}
        if auth: headers['Authorization']='Bearer '+self.server.token
        if origin: headers['Origin']=origin
        req=urllib.request.Request(self.url+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
        try:
            with urllib.request.urlopen(req) as r: return r.status,json.load(r)
        except urllib.error.HTTPError as error:
            return error.code,json.load(error)
    def test_auth_and_origin(self):
        self.assertEqual(self.call('/api/state',auth=False)[0],401)
        self.assertEqual(self.call('/api/state',origin='https://example.org')[0],403)
        status,state=self.call('/api/state')
        self.assertEqual(status,200); self.assertEqual(state['integration'],'deshabilitada')
    def test_consent_and_missing_inputs(self):
        self.assertEqual(self.call('/api/model',{'name':'Prueba','authorized':False})[0],400)
        self.assertEqual(self.call('/api/infer',{'model_id':uuid.uuid4().hex,'audio_id':uuid.uuid4().hex})[0],400)
        self.assertEqual(self.call('/api/train',{'dataset_id':uuid.uuid4().hex,'name':'Prueba'})[0],400)
    def test_no_integration_or_execution(self):
        self.assertEqual(self.call('/api/integrate',{})[0],404)
        self.assertEqual(self.call('/execute',{'command':'calc'})[0],404)
    def test_traversal_and_ids(self):
        for value in ['../voice','C:/secret','0'*33,None]:
            with self.assertRaises(ValueError): identifier(value)
        self.assertEqual(self.call('/api/audio/../../connection.json')[0],404)

class CheckpointTests(unittest.TestCase):
    def test_reject_training_checkpoint_and_pickle(self):
        import torch
        from voice_lab.worker import inspect_model
        initialize(); path=DATA/'bad.pth'
        torch.save({'model':{'weight':torch.ones(1)}},path)
        with self.assertRaises(ValueError): inspect_model(path)
        marker=DATA/'PICKLE_MUST_NOT_EXECUTE'
        class Probe:
            def __reduce__(self): return (eval,(f"__import__('pathlib').Path({str(marker)!r}).write_text('unsafe')",))
        torch.save(Probe(),path)
        with self.assertRaises(pickle.UnpicklingError): inspect_model(path)
        self.assertFalse(marker.exists())
    def test_index_dimension_and_optional_index(self):
        import torch,faiss,numpy as np
        from voice_lab.worker import inspect_model
        initialize(); path=DATA/'shape-test.pth'; index=DATA/'wrong.index'
        from voice_lab.common import HOME
        fixture=HOME/'qa-data/fixture.pth'
        if not fixture.exists(): self.skipTest('Ejecutar antes smoke_test con recursos base en qa-data.')
        path.write_bytes(fixture.read_bytes())
        self.assertIsNone(inspect_model(path)['index'])
        ix=faiss.IndexFlatL2(256);ix.add(np.ones((1,256),dtype='float32'));faiss.write_index(ix,str(index))
        with self.assertRaises(ValueError): inspect_model(path,index)

class IntegrationTests(ApiTests):
    def test_real_upload_import_conversion_rating(self):
        from voice_lab.common import HOME
        fixture=HOME/'qa-data/fixture.pth'; ix=HOME/'qa-data/fixture.index'
        if not fixture.exists(): self.skipTest('Ejecutar smoke_test antes.')
        def upload(path):
            req=urllib.request.Request(self.url+'/api/upload?name='+path.name,data=path.read_bytes(),
                headers={'Authorization':'Bearer '+self.server.token,'Content-Type':'application/octet-stream'})
            with urllib.request.urlopen(req,timeout=60) as response: return json.load(response)['upload_id']
        def wait(job_id):
            deadline=time.monotonic()+180
            while time.monotonic()<deadline:
                jobs=self.call('/api/state')[1]['jobs']
                row=next(j for j in jobs if j['id']==job_id)
                if row['ok'] is not None:
                    self.assertTrue(row['ok'],row)
                    return row['result']
                time.sleep(.3)
            self.fail('Trabajo excedió el tiempo de prueba.')
        pth=upload(fixture); index=upload(ix)
        code,job=self.call('/api/model',dict(name='Prueba técnica MIT: no BMO',pth_id=pth,index_id=index,
                            authorized=True,provenance='Recursos base Applio MIT, solo ensayo técnico.'))
        self.assertEqual(code,202)
        model=wait(job['job_id'])
        self.assertFalse(model['approved_for_bmo'])
        source=Path(os.environ['LOCALAPPDATA'])/'BMO/private/voice/voz-base-android.wav'
        up=upload(source)
        code,audiojob=self.call('/api/audio',dict(upload_id=up,name='TTS sintético de prueba'))
        self.assertEqual(code,202); audio=wait(audiojob['job_id'])
        code,inferjob=self.call('/api/infer',dict(model_id=model['id'],audio_id=audio['audio_id'],device='cpu',index_rate=.3))
        self.assertEqual(code,202); result=wait(inferjob['job_id'])
        self.assertEqual(result['pitch'],0); self.assertEqual(len(result['runs']),2)
        req=urllib.request.Request(self.url+'/api/audio/'+result['runs'][1]['audio_id'],headers={'Authorization':'Bearer '+self.server.token})
        with urllib.request.urlopen(req) as response: self.assertEqual(response.read(4),b'RIFF')
        code,_=self.call('/api/rating',dict(job_id=inferjob['job_id'],quality=2,pronunciation=2,timbre=1,expressivity=2,notes='Prueba técnica, no valoración de personaje.'))
        self.assertEqual(code,200)
        self.assertEqual(self.call('/api/integrate',{})[0],404)

if __name__=='__main__': unittest.main()
