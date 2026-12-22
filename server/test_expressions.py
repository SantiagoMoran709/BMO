import json
import unittest
from unittest.mock import Mock
from server.expressions import ReplyDecoder,decode_reply,validate_expression,NEUTRAL,EMOTIONS,SCHEMA
from server.streaming import stream_reply,build_payload
from server.context_signals import classify

class ExpressionTests(unittest.TestCase):
    def test_all_twenty_and_invalid_metadata_falls_back(self):
        self.assertEqual(len(EMOTIONS),20)
        for emotion in EMOTIONS:
            self.assertEqual(validate_expression(dict(NEUTRAL,emotion=emotion))['emotion'],emotion)
        for v in [None,{},dict(NEUTRAL,intensity=True),dict(NEUTRAL,intensity=float('nan')),
                  dict(NEUTRAL,intensity=2),dict(NEUTRAL,animation='execute'),dict(NEUTRAL,emotion='evil')]:
            self.assertEqual(validate_expression(v),NEUTRAL)
    def test_every_boundary_escapes_unicode_and_decimal_metadata(self):
        value={'text':'Dice: "hola". Una línea\ny música 🥳.','emotion':'happy','intensity':0.75,'animation':'nod'}
        for ascii in (True,False):
            raw=json.dumps(value,ensure_ascii=ascii)
            for split in range(len(raw)+1):
                decoder=ReplyDecoder();text=decoder.feed(raw[:split])+decoder.feed(raw[split:])
                self.assertEqual(text,value['text']);self.assertEqual(decoder.expression()['emotion'],'happy')
            decoder=ReplyDecoder();self.assertEqual(''.join(decoder.feed(x) for x in raw),value['text'])
    def test_key_inside_string_and_unknown_keys_never_spoken(self):
        raw=json.dumps({'animation':'nod','extra':'"text": "TRAMPA"','text':'Respuesta real.','emotion':'curious','intensity':.6})
        decoder=ReplyDecoder()
        self.assertEqual(''.join(decoder.feed(c) for c in raw),'Respuesta real.')
        self.assertNotIn('TRAMPA',decoder.text)
    def test_truncated_metadata_keeps_only_text_neutral(self):
        text,expression=decode_reply('{"text":"Una respuesta útil.","emotion":"ang')
        self.assertEqual(text,'Una respuesta útil.');self.assertEqual(expression,NEUTRAL)
        self.assertEqual(decode_reply('Respuesta antigua.'),('Respuesta antigua.',NEUTRAL))
    def test_streams_text_before_json_finishes_without_speaking_controls(self):
        closed=[]
        def events(payload):
            self.assertEqual(payload['format'],'json')
            try:
                yield {'message':{'content':'{"text":"Un robot encontró una estrella perdida. '}}
                yield {'message':{'content':'La llevó a casa.","emotion":"happy","intensity":0.7,"animation":"nod"}'},'done':True}
            finally:closed.append(True)
        output=stream_reply([{'role':'user','content':'Cuéntame una historia.'}],Mock(),events)
        first=next(output);self.assertEqual(first['type'],'part');self.assertEqual(closed,[])
        rest=list(output);self.assertEqual(rest[-1]['expression']['emotion'],'happy')
        self.assertNotIn('animation',rest[-1]['reply']);self.assertTrue(closed)
    def test_desktop_classification_is_conservative(self):
        for process in ('chrome.exe','javaw.exe','unknown-game.exe','firefox.exe'):
            self.assertEqual(classify(process),'none')
        self.assertEqual(classify('CODE.EXE'),'programming')
        self.assertEqual(classify('spotify.exe'),'music_app')
        self.assertEqual(classify('vlc.exe'),'media')
    def test_short_text_is_released_before_metadata_tokens(self):
        def events(_):
            yield {'message':{'content':'{"text":"Son siete días."'}}
            yield {'message':{'content':',"emotion":"neutral","intensity":0.5,"animation":"none"}'},'done':True}
        output=stream_reply([{'role':'user','content':'¿Cuántos días tiene la semana?'}],Mock(),events)
        self.assertEqual(next(output)['text'],'Son siete días.')
        self.assertEqual(list(output)[-1]['expression'],NEUTRAL)
    def test_duplicate_text_key_rejected(self):
        with self.assertRaises(ValueError):decode_reply('{"text":"Primero.","text":"Segundo."}')

if __name__=='__main__':unittest.main()
