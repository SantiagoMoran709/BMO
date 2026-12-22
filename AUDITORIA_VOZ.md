# Auditoría de voz y laboratorio RVC — 28 de noviembre de 2026

## Dictamen

El sistema actual sí hace síntesis condicionada por una voz de referencia, llamada
habitualmente clonación zero-shot. No se entrenó ni ajustó un modelo específico
de BMO. Los pesos son un modelo general de Chatterbox para español latinoamericano.
El parecido con BMO sigue rechazado por el usuario: no es una réplica conseguida.

También se añadieron modificaciones superficiales al audio. La última versión
activa eleva medio semitono por remuestreo y acorta aproximadamente un 2.8 % la
duración. Eso no es clonación. No habría sido correcto presentar esa modificación
como un avance demostrado de identidad vocal. El laboratorio nuevo no la utiliza.

## Qué hace cada parte del sistema actual

| Componente | Función real | Evidencia local |
| --- | --- | --- |
| Ollama, modelo `bmo`/Qwen 2.5 3B | Genera texto de respuesta; no genera voz | `server/bmo_server.py`, `/chat` |
| Chatterbox es-MX/LatAm V3 | Texto a voz condicionado por referencia, sin entrenamiento propio | `voice/engine.py`, `prepare_conditionals` y `generate` |
| Codificador de voz | Extrae representación del hablante a partir del audio | código oficial en `%LOCALAPPDATA%/BMO/voice-source-latam/chatterbox/src/chatterbox/tts.py` |
| Tokens de referencia T3 | Condicionan el generador con el comienzo de la referencia | `prepare_conditionals`, ventana inicial de referencia |
| Decodificador S3Gen | Convierte los tokens en señal de audio usando referencia acústica | mismo código oficial |
| `small_robot_audio` | Eleva 0.5 semitonos mediante remuestreo y luego suaviza | `voice/pronunciation.py` |
| `soften_audio` | Filtro suave y compresión; no aprende una identidad vocal | mismo archivo |
| Android TTS | Alternativa local si falla la voz de la laptop | app Android, perfil de referencia y fallback |

La referencia activa reúne 22.4 s seleccionados de tres videos. Tener más segundos
concatenados no equivale a entrenamiento ni garantiza que se preserve la identidad
entre frases. Los audios incluyen interpretaciones y condiciones de grabación
distintas. La separación vocal reduce música, pero puede introducir artefactos.

La elevación de pitch, variar CFG, exageración o semilla y ajustar filtros no
resuelve por sí solo las limitaciones de identidad del modelo base. Las similitudes
de embedding usadas en pruebas anteriores NO son un porcentaje de clonación.
Una transcripción correcta tampoco demuestra timbre o acento correctos.

## Evaluación de RVC

RVC es conversión de voz: recibe audio hablado y un modelo entrenado de destino.
No escribe la respuesta ni inventa por sí solo una interpretación convincente.
La cadena candidata sería: texto de Ollama → voz de origen local → RVC → audio.
La intención, ritmo y pronunciación de la voz de origen siguen siendo importantes.
La evaluación de la forma de expresarse se mantiene separada del parecido de timbre.

Se eligió el motor de Applio, basado en RVC, por su compatibilidad local con
inferencia y entrenamiento y porque no obliga a usar el antiguo entorno fairseq.
No se activan Edge TTS, servicios externos ni plugins. Se usa únicamente su motor
de conversión/entrenamiento, mediante procesos controlados desde un laboratorio propio.

Código fijado a `IAHispano/Applio` revisión
`b04a24baec709cbfac1e4bb9e960dde730906b62`. Python 3.11, Torch/Torchaudio
2.6.0 CUDA 12.4 y dependencias congeladas en `voice_lab/requirements.lock.txt`.
Esta selección de dependencias difiere del requirements completo del proyecto
externo; se verificó con las pruebas locales indicadas abajo, no se declara soporte
universal para todas las funciones de Applio.

## Hardware comprobado

| Elemento | Estado observado |
| --- | --- |
| Equipo | HP Victus; Windows 11 Home Single Language x64 |
| CPU | Intel i5-11400H, 6 núcleos/12 hilos |
| RAM visible | 23.6 GiB; alrededor de 8.4 GiB disponibles durante inspección |
| GPU | RTX 3050 Laptop, 4096 MiB; driver 610.91 |
| Disco C inicial | 106.8 GiB libres antes de descargar recursos RVC |
| CUDA en entorno nuevo | Disponible; multiplicación de matrices GPU verificada |
| Conversión RVC CPU/GPU | Comprobada con pesos base técnicos, no modelo de BMO |

La conversión GPU es viable con archivos cortos. El entrenamiento de una voz útil
con 4 GB requiere un perfil reducido y uso exclusivo suficiente de VRAM; no se ha
certificado un entrenamiento GPU prolongado. El laboratorio propone 32 kHz, batch 1,
checkpointing, sin caché de dataset en GPU. No detiene BMO para liberar memoria.
Si no hay al menos 3.1 GiB libres, rechaza el intento de entrenamiento GPU.
Ese umbral es una precaución de recursos, no una garantía de que cualquier dataset quepa.

En Windows WDDM, memoria libre que informa CUDA y la de nvidia-smi pueden diferir.
Se toma el mínimo para decidir si intentar un trabajo GPU. CPU queda disponible,
con tiempos de entrenamiento mucho mayores.

## Qué se ha medido y qué falta

`qa/rvc-smoke.json` registra una prueba real de importación .pth/.index y conversión
de un audio sintético de Android de 3 s con pesos base oficiales e índice artificial.
Son fixtures de ingeniería guardados en una carpeta de QA separada: no se ofrecen
como voz de BMO ni aparecen en el catálogo normal del laboratorio.

| Medición técnica | CPU | GPU |
| --- | ---: | ---: |
| Primera pasada, carga y conversión | 11.53 s | 7.86 s |
| Segunda pasada, modelos ya en memoria | 3.49 s | 1.72 s |
| RTF segunda pasada | 1.16 | 0.57 |
| Pico de memoria CUDA asignada al proceso RVC | — | 1005 MiB |

Los tiempos no incluyen texto de Ollama, TTS de origen, micrófono, reproducción ni
arranque del proceso Python. El laboratorio actual usa procesos por trabajo: la
carga inicial vuelve a existir en otro trabajo. La segunda pasada mide el potencial
con modelos residentes; no es una promesa de latencia final de BMO. Un primer ensayo
CPU tardó 26.18 s en frío, mostrando variación por carga/cachés.

Calidad, pronunciación, timbre y expresividad de una voz RVC de BMO siguen **sin
evaluar**: el usuario confirmó que solo dispone de los videos, sin modelo RVC ni
grabaciones con autorización de entrenamiento confirmada. No se descargó un modelo
de personaje de procedencia incierta y no se entrenó con esos videos.

El laboratorio permite escucha referencia/origen/RVC, puntuaciones separadas 1–5,
notas por segundo, duración, nivel RMS, pico, saturación y latencia de dos pasadas.
No inventa una nota objetiva de naturalidad ni porcentajes de parecido.

El recorrido de entrenamiento se prueba aparte con TTS sintético repetido y una
época técnica. Su resultado y estado están en `qa/rvc-training-smoke.json`; ese
ensayo no valida la calidad de un modelo personalizado ni el tiempo de un dataset real.

## Preservación de BMO y autorización final

El laboratorio usa puerto 8766 y almacenamiento propio fuera de OneDrive.
No tiene endpoints para aplicar una voz a BMO, modificar Android, cambiar Ollama ni
editar el servidor actual. El puerto 8765, el activador, la conversación de 15 s,
el trato de tú y el perfil actual permanecen separados. Las 8 pruebas HTTP
existentes de BMO pasaron durante esta revisión.

Importar, entrenar o guardar una valoración NO constituye aprobación de integración.
Los manifests nuevos registran `approved_for_bmo: false`. Se requiere que el usuario
apruebe un audio concreto antes de plantear un cambio definitivo de la voz de BMO.

## Fuentes primarias

- Modelo y ejemplo de clonación por referencia: https://huggingface.co/ResembleAI/Chatterbox-Multilingual-es-mx-latam
- Código exacto usado para Chatterbox: https://huggingface.co/spaces/ResembleAI/Chatterbox-Multilingual-TTS-es-mx-latam
- Proyecto RVC: https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI
- Motor Applio fijado: https://github.com/IAHispano/Applio/tree/b04a24baec709cbfac1e4bb9e960dde730906b62
- Recursos base y condiciones: https://huggingface.co/IAHispano/Applio

Los SHA256 de los recursos descargados se verifican y quedan en
`%LOCALAPPDATA%/BMO/rvc-lab/installation.json`. La licencia del software o de los
pesos base no concede automáticamente permiso para clonar la interpretación de un personaje.
