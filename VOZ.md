# Voz de BMO — pruebas locales

El 29 de noviembre el usuario eligió la propuesta de voz propia «Compañero curioso»,
outputs/bmo-companero-curioso-v1.wav. Se activa como voz de la laptop, con la misma
referencia sintética Android, expresividad .40, CFG .40 y temperatura .60.
No utiliza los videos del personaje ni ajustes de pitch/velocidad. El laboratorio
RVC sigue separado y no se integró ningún modelo RVC.

Para reproducir el muestreo aprobado se fija semilla 17 antes de cargar el modelo
y se restaura el estado RNG posterior a la carga antes de cada generación. Se
mantienen 4 hilos y el mismo suavizado de la muestra. El saludo propio se guarda
como saludo-bmo-companero-curioso-v1.wav. Trato de tú y activación sin cambios.

## Historial: perfil anterior basado en videos (28 de noviembre)

- Referencias actuales: videos de WhatsApp de las 3:15:26, 3:16:03 y 3:17:09 PM.
- Recortes respectivos: 0–6.5, 0.2–9.4 y 0–6.4 segundos. Se excluyeron los finales
  musicales y la parte más angustiada del segundo clip. Los originales se conservan intactos.
- Referencia combinada `referencia-bmo-3videos-v2.wav`, 22.4 segundos, orden 2/3/1.
  El segundo video guía el ritmo inicial; los tres aportan material al codificador
  de voz. No se entrenó un modelo nuevo con estos fragmentos.
- Limpieza: separación vocal local UVR-MDX-NET-Voc_FT.onnx (66.8 MB), luego mono
  PCM de 24 kHz, filtro de graves y ajuste de nivel.
- Modelo de síntesis: Chatterbox Multilingual es-MX/LatAm V3, CUDA cuando está disponible.
- Intensidad .28, CFG .25 y temperatura .55. Matiz de robot pequeño con carácter
  infantil: medio semitono ascendente mediante remuestreo suave (duración un
  2.8 % menor), reducción suave de agudos y compresión ligera. No se añade ruido
  metálico, distorsión ni vocoder. Se conserva la referencia que el usuario valoró
  como cada vez más cercana; este matiz nuevo sigue pendiente de valoración.
- Seseo explícito solo al generar audio: «gracias» se entrega al sintetizador
  como «grasias». El chat sigue mostrando «gracias». No es un cambio del idioma
  del teléfono ni una afirmación de acento perfecto.
- El modelo y el servidor tienen instrucciones de tuteo y español neutro de doblaje:
  cercanía al mexicano sin modismos nacionales. Se prioriza contestar al tema,
  sin repetir saludos, nombre ni invitaciones a jugar en cada turno.

## Ubicaciones privadas (fuera de OneDrive)

En `%LOCALAPPDATA%\BMO`:

- `voice-env`: Python 3.11.15, Torch/Torchaudio 2.6.0 CPU, dependencias de síntesis.
- `voice-gpu-env`: Torch/Torchaudio 2.6.0 CUDA 12.4, entorno activo.
- `transcribe-env`: Faster Whisper base INT8 CPU para revisar las muestras localmente.
- `audio-env`: entorno separado de limpieza (audio-separator 0.48.0, NumPy 2).
  No mezclarlo con voice-env (NumPy 1.26.4).
- `private/voice/referencia-bmo-limpia.wav`: referencia anterior, conservada.
- `private/voice/referencia-bmo-3videos-v2.wav`: referencia actual.
- `private/voice/referencias-3videos-manifest.json`: recortes y hashes.
- `private/voice/latam-model`: pesos y archivos compartidos de inferencia.
- `voice-source-latam`: código del Space oficial, revisión
  `0d2648c4c1637eccfa8d45c7e192a0ad8d5b1fca`.
- `models/huggingface`: caché de la primera prueba Multilingual V2.

La voz no requiere API de pago. Las referencias se procesan localmente; no se
suben a Hugging Face ni a un servicio de clonación. Solo se descargaron código
y pesos públicos. Perth se mantiene en el motor de inferencia.

## Procedencia y hashes de los pesos regionales

Repositorio oficial:
https://huggingface.co/ResembleAI/Chatterbox-Multilingual-es-mx-latam

| Archivo | Bytes | SHA256 verificado |
| --- | ---: | --- |
| t3_es_mx_latam.safetensors | 2143990280 | c66c4517f11c2b35a56e28615c0689deb864cbc411e329552223bbd0a6a063f8 |
| s3gen_v3.pt | 1056903694 | f7abce4b196dae2d08d9296cbebc6521b046079577643b42a19a03499d08721e |

Código oficial de inferencia:
https://huggingface.co/spaces/ResembleAI/Chatterbox-Multilingual-TTS-es-mx-latam

Limpieza vocal:
https://github.com/nomadkaraoke/python-audio-separator

Se usó descarga HTTP directa para los pesos regionales tras observar falta de
progreso en el descargador de Hugging Face; ambos hashes coinciden con los
metadatos del repositorio. No se habilitó modo desarrollador de Windows ni se
necesitaron privilegios de administrador para los enlaces de caché.

## Muestras y evaluación

Las muestras de `outputs/` incluyen JSON con tiempos, texto y configuración:

1. `bmo-voz-prueba.wav`: Multilingual V2; rechazada por acento/aspereza.
2. `bmo-voz-latina-suave.wav`: primer LatAm V3; todavía rechazada.
3. `bmo-voz-conversion-latina.wav`: conversión de voz base Android es-US; alternativa.
4. `bmo-voz-latina-limpia.wav`: referencia vocal limpiada; elegida como dirección.
5. `bmo-voz-latina-final.wav`: ajuste adicional suave, seseo y referencia limpia.

Las pruebas de conversión y referencia limpia se ejecutaron en paralelo, por lo
que sus tiempos no son una comparación de rendimiento en condiciones iguales.
La primera muestra V2 tardó 40.5 s para 4.74 s de audio; la primera LatAm V3
tardó 20.6 s para 3.12 s. No son tiempos garantizados para conversaciones.

El puente usa `/speech` con autenticación y salida WAV. Solo se guarda el saludo
fijo «Aquí estoy, te escucho» para evitar regenerarlo. Las demás respuestas se
generan en memoria; Android reproduce un archivo temporal privado y lo elimina.

## Límites pendientes

La separación vocal puede dejar residuos y no vuelve perfecta la referencia.
La semejanza perceptiva y el acento requieren evaluación del usuario. La voz
clonada puede tardar bastante más que el modelo de conversación; las voces
Android siguen disponibles para priorizar rapidez.

## Aceleración y comparación desde el video

Se instaló un entorno independiente `voice-gpu-env` con Torch 2.6.0 CUDA 12.4.
T3 usa FP16 y el decodificador FP32, con 20 pasos. La prueba de audio caliente
tardó 8.96 s para 5.92 s de audio y reservó 2308 MiB de VRAM. Una respuesta
completa posterior tardó 2.74 s de chat y 6.71 s de síntesis (9.45 s total,
sin dictado ni reproducción). Ollama usa CPU para evitar competir por VRAM.
El iniciador precarga la voz antes de abrir la app.

El usuario sigue pidiendo mayor parecido. `voice/comparar_referencia.py` genera
dos nuevas muestras usando directamente la referencia vocal extraída de su video:
expresividad/CFG 0.15/0.2 y 0.35/0.3. Son pruebas perceptivas pendientes,
no una voz aprobada ni un modelo entrenado específicamente con BMO.

La siguiente revisión incorpora los tres nuevos videos. Se revisaron imágenes y
transcripción automática, se separaron voces con MDX y se hicieron dos pruebas:
`bmo-tres-videos-neutro.wav` (orden 3/1/2) y `bmo-video-reflexivo.wav` (solo video 2).
Ambas dieron la frase esperada al transcribirlas; esto no certifica el acento ni
el parecido. La versión activa combina 2/3/1 con expresividad/CFG 0.20/0.25.
Muestra activa: `outputs/bmo-latino-neutro-3videos.wav`. Saludo propio de esta
versión: `saludo-bmo-3videos-v2.wav`, para no reutilizar audio de la voz anterior.
`qa/conversacion-neutra-3videos.json` registra tres casos sintéticos de contexto
y tuteo; `qa/perfil-activo-3videos.json` registra la síntesis real del puente.

### Ajuste posterior: robot pequeño con matiz infantil

El perfil activo conserva referencia-bmo-3videos-v2.wav, con expresividad .28,
CFG .25, temperatura .55 y medio semitono de elevación suave al terminar.
Muestra actual: outputs/bmo-robot-pequeno.wav; saludo actual:
saludo-bmo-robot-pequeno-v1.wav. Las muestras anteriores se conservan como
historial. El ajuste perceptivo todavía requiere valoración del usuario.

### Comparación posterior de parecido

Se compararon cinco variantes adicionales mediante voice/afinar_identidad.py
(con y sin --fino). Las métricas y transcripciones están en qa/afinacion-identidad*.json
 y qa/inteligibilidad-identidad*.json. No se observó una mejora consistente que
justificara sustituir automáticamente el perfil activo. Se presentan las muestras
bmo-identidad-fina.wav y bmo-identidad-ligera.wav para valoración perceptiva.
El usuario distingue el parecido de la voz de la manera de expresarse; esta
última petición queda pendiente como ajuste separado.

Las muestras bmo-identidad-fina.wav y bmo-identidad-ligera.wav fueron rechazadas por el usuario por alejarse del original. No se aplicaron al perfil activo. Se retoma como base bmo-robot-pequeno.wav, todavía sin aceptación final del parecido.
