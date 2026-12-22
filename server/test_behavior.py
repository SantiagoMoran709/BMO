import unittest
from unittest.mock import patch
from bmo_server import ollama
from server.behavior import needs_correction,arithmetic_reply,narrative_instruction

class BehaviorTests(unittest.TestCase):
    def test_narrative_request_does_not_capture_definition(self):
        self.assertTrue(narrative_instruction('¿Me puedes contar una historia?'))
        self.assertFalse(narrative_instruction('¿Qué es un cuento?'))
        self.assertFalse(narrative_instruction('Explícame la historia de Guatemala.'))
    def test_simple_arithmetic_is_exact_and_does_not_run_code(self):
        self.assertEqual(arithmetic_reply('¿Cuánto es 15 más 27?'),'El resultado es 42.')
        self.assertEqual(arithmetic_reply('10 por 4'),'El resultado es 40.')
        self.assertEqual(arithmetic_reply('1,5 + 2,5'),'El resultado es 4.')
        self.assertIn('no está definida',arithmetic_reply('2 entre 0'))
        self.assertIsNone(arithmetic_reply('15 + __import__("os")'))
        with patch('bmo_server.ollama_request') as call:
            self.assertEqual(ollama([{'role':'user','content':'15 más 27'}])['reply'],'El resultado es 42.')
            call.assert_not_called()
    def test_echo_or_delegated_request(self):
        self.assertTrue(needs_correction('¿Qué es la RAM?','Que es la RAM?'))
        self.assertTrue(needs_correction('Cuéntame una historia.','¿Qué historia quieres contarme?'))
        self.assertTrue(needs_correction('Quiero un cuento','¿Puedes contarme un cuento?'))
        self.assertFalse(needs_correction('Quiero un cuento','Había una estrella que aprendió a brillar. Al final, iluminó su casa.'))
        self.assertFalse(needs_correction('Busca algo cerca de mí','¿En qué ciudad estás?'))
    def test_retry_once_preserves_question_and_history(self):
        messages=[{'role':'user','content':'¿Qué es la RAM?'}]
        results=[{'message':{'content':'¿Qué es la RAM?'}},
                 {'message':{'content':'Es la memoria temporal que usan los programas abiertos.'},'done_reason':'stop'}]
        with patch('bmo_server.ollama_request',side_effect=results) as call:
            response=ollama(messages)
            self.assertEqual(call.call_count,2)
            self.assertIn('memoria temporal',response['reply'])
            self.assertTrue(response['timings']['corrected'])
            self.assertTrue(call.call_args[0][0]['messages'][-1]['content'].startswith(messages[-1]['content']))
            self.assertEqual(messages[-1]['content'],'¿Qué es la RAM?')
    def test_no_retry_for_answer_and_bounded_retry_for_repeated_failure(self):
        question=[{'role':'user','content':'¿Qué es la RAM?'}]
        with patch('bmo_server.ollama_request',return_value={'message':{'content':'Memoria temporal.'}}) as call:
            ollama(question);self.assertEqual(call.call_count,1)
        with patch('bmo_server.ollama_request',return_value={'message':{'content':'¿Qué es la RAM?'}}) as call:
            with self.assertRaises(ValueError):ollama(question)
            self.assertEqual(call.call_count,2)

if __name__=='__main__':unittest.main()
