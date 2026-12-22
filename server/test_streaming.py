import json
import threading
import unittest
import urllib.request
from unittest.mock import Mock,patch
from bmo_server import Server
from server.streaming import TextParts,stream_reply,build_payload
from server.behavior import response_mode

class TextStreamingTests(unittest.TestCase):
    def test_parts_preserve_words_decimal_and_unicode(self):
        source='El valor es 3.14 y el robot encontró una estrella. Después volvieron juntos a casa. '*6
        splitter=TextParts();parts=[]
        for letter in source: parts+=splitter.feed(letter)
        parts+=splitter.feed('',final=True)
        self.assertEqual(''.join(parts).replace(' ',''),source.replace(' ',''))
        self.assertTrue(all(len(p)<=(80 if i==0 else 130) for i,p in enumerate(parts)))
        self.assertIn('3.14',' '.join(parts))
    def test_profile_depends_on_request_and_preserves_history(self):
        self.assertEqual(response_mode('¿Qué es la RAM?'),'short')
        self.assertEqual(response_mode('Cuéntame una historia.'),'story')
        self.assertEqual(response_mode('Explícame la RAM paso a paso y con detalle.'),'detail')
        messages=[{'role':'user','content':'Cuéntame una historia.'}]
        p,_=build_payload(messages,True)
        self.assertTrue(p['stream']);self.assertEqual(messages[0]['content'],'Cuéntame una historia.')
        self.assertLess(build_payload([{'role':'user','content':'¿Qué es RAM?'}])[0]['options']['num_predict'],p['options']['num_predict'])
    def test_direct_greeting_and_calculation_do_not_use_model(self):
        call=Mock(side_effect=AssertionError('No usar Ollama'))
        for text,expected in [('Hola','Hola.'),('15 más 27','42')]:
            events=list(stream_reply([{'role':'user','content':text}],call))
            self.assertEqual(events[-1]['type'],'done');self.assertIn(expected,events[0]['text'])
        call.assert_not_called()
    def test_echo_is_corrected_before_any_audio_part(self):
        question='¿Puedes explicarme qué es la memoria RAM?'
        def upstream(_):
            yield {'message':{'content':question+' '}}
            yield {'message':{'content':''},'done':True}
        once=Mock(return_value={'message':{'content':'Es la memoria temporal de la computadora.'},'done_reason':'stop'})
        output=list(stream_reply([{'role':'user','content':question}],once,upstream))
        self.assertTrue(output[-1]['timings']['corrected']);once.assert_called_once()
        self.assertNotIn(question,' '.join(e.get('text','') for e in output))
    def test_cancellation_closes_upstream(self):
        closed=[]
        def upstream(_):
            try:
                yield {'message':{'content':'Un robot encontró una estrella perdida. '}}
                yield {'message':{'content':'La ayudó a volver a casa.'},'done':True}
            finally:closed.append(True)
        output=stream_reply([{'role':'user','content':'Cuéntame una historia.'}],Mock(),upstream)
        self.assertEqual(next(output)['type'],'part');output.close()
        self.assertEqual(closed,[True])
    def test_missing_final_marker_fails(self):
        def upstream(_):yield {'message':{'content':'Texto incompleto'}}
        with self.assertRaises(ValueError):list(stream_reply([{'role':'user','content':'¿Qué es RAM?'}],Mock(),upstream))
    def test_output_limit_is_reported_not_hidden(self):
        def upstream(_):
            yield {'message':{'content':'Un robot exploró un mundo lejano'},'done':True,'done_reason':'length'}
        output=list(stream_reply([{'role':'user','content':'Cuéntame una historia.'}],Mock(),upstream))
        self.assertTrue(output[-1]['truncated'])

class StreamHttpTests(unittest.TestCase):
    def setUp(self):
        self.server=Server(0,'t'*48)
        threading.Thread(target=self.server.serve_forever,daemon=True).start()
        self.url='http://127.0.0.1:'+str(self.server.server_port)
    def tearDown(self):self.server.shutdown();self.server.server_close()
    def request(self,path,data):
        return urllib.request.Request(self.url+path,data=json.dumps(data).encode(),headers={
            'Authorization':'Bearer '+'t'*48,'Content-Type':'application/json'})
    def test_first_part_arrives_before_generation_finishes_and_speech_can_run(self):
        finish=threading.Event()
        def upstream(_):
            yield {'message':{'content':'Un robot encontró una estrella perdida. '}}
            finish.wait(3)
            yield {'message':{'content':'La ayudó a regresar al cielo.'},'done':True,'eval_count':20}
        with patch('server.streaming.ollama_events',side_effect=upstream),patch.object(self.server.voice,'generate',return_value=b'RIFFtest'):
            with urllib.request.urlopen(self.request('/chat_stream',{'messages':[{'role':'user','content':'Cuéntame una historia.'}]}),timeout=5) as response:
                self.assertIn('ndjson',response.headers['Content-Type'])
                first=json.loads(response.readline());self.assertEqual(first['type'],'part')
                self.assertFalse(finish.is_set())
                with urllib.request.urlopen(self.request('/speech',{'text':first['text']}),timeout=2) as audio:
                    self.assertEqual(audio.read(),b'RIFFtest')
                finish.set();rest=[json.loads(line) for line in response if line.strip()]
                self.assertEqual(rest[-1]['type'],'done')
    def test_early_error_is_explicit_and_lock_released(self):
        def upstream(_):
            raise ValueError('falló upstream')
            yield
        with patch('server.streaming.ollama_events',side_effect=upstream):
            with urllib.request.urlopen(self.request('/chat_stream',{'messages':[{'role':'user','content':'¿Qué es RAM?'}]})) as response:
                self.assertEqual(json.loads(response.readline())['type'],'error')
        self.assertTrue(self.server.inference.acquire(timeout=1));self.server.inference.release()

if __name__=='__main__':unittest.main()
