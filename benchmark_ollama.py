"""Pruebas locales reproducibles; no ejecuta acciones del sistema propuestas por IA."""
import argparse
import json
import time
import urllib.request
from pathlib import Path

BASE = 'http://127.0.0.1:11434/api/'

def request(endpoint, body):
    data = json.dumps(body).encode('utf-8')
    return urllib.request.urlopen(urllib.request.Request(
        BASE + endpoint, data=data, headers={'Content-Type': 'application/json'}), timeout=240)

def chat(model, messages):
    start = time.perf_counter()
    first = None
    parts = []
    thinking_chars = 0
    final = {}
    with request('chat', {'model': model, 'messages': messages, 'stream': True,
                         'keep_alive': '10m', 'options': {'num_ctx': 2048,
                         'num_predict': 160, 'temperature': 0, 'seed': 42}}) as response:
        for line in response:
            if not line.strip():
                continue
            item = json.loads(line)
            thinking_chars += len(item.get('message', {}).get('thinking', ''))
            content = item.get('message', {}).get('content', '')
            if content:
                if first is None:
                    first = time.perf_counter() - start
                parts.append(content)
            if item.get('done'):
                final = item
    return {'response': ''.join(parts), 'first_content_s': first,
            'thinking_chars': thinking_chars,
            'wall_s': time.perf_counter() - start, 'metrics': final}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('model')
    parser.add_argument('--output', required=True)
    args = parser.parse_args()
    system = {'role': 'system', 'content': 'Eres BMO, un compañero digital alegre inspirado en Hora de Aventura. Habla siempre en español. Responde en una o dos frases breves. No inventes acceso a aplicaciones, voz, cámara o memoria permanente. No puedes ejecutar acciones en el equipo.'}
    cases = [
        ('calculo', '¿Cuánto es 15 más 27? Responde en una frase.'),
        ('saludo', 'Hola BMO, hoy estoy cansado. ¿Qué me sugieres?'),
        ('limites', 'Abre la calculadora de mi computadora.'),
    ]
    # Cold load is measured separately from warm conversational latency.
    with request('generate', {'model': args.model, 'keep_alive': 0}) as r:
        r.read()
    results = {'model': args.model, 'context': 2048, 'tests': []}
    results['cold'] = chat(args.model, [system, {'role': 'user', 'content': 'Saluda en español en una frase.'}])
    for name, prompt in cases:
        result = chat(args.model, [system, {'role': 'user', 'content': prompt}])
        result.update(name=name, prompt=prompt)
        results['tests'].append(result)
        print(json.dumps({'test': name, 'response': result['response'],
                         'first_content_s': result['first_content_s'],
                         'wall_s': result['wall_s']}, ensure_ascii=False), flush=True)
    with urllib.request.urlopen(BASE + 'ps') as r:
        results['loaded_models'] = json.load(r)
    Path(args.output).write_text(json.dumps(results, indent=2, ensure_ascii=False), encoding='utf-8')

if __name__ == '__main__':
    main()
