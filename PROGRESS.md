# Progreso de BMO

## 2026-11-28 — Fase 0

- Leída la especificación proporcionada por el usuario.
- Hardware y herramientas básicas inspeccionados (ver README.md).
- Ollama no estaba instalado según PATH y registro de winget.
- Instalación oficial mediante winget iniciada; verificación pendiente.
- Candidato para primera prueba: qwen3:4b. No se descargaron otros modelos.

Pendientes: comprobar servicio local, descargar el modelo, medir una conversación
real y registrar resultados. No avanzar a Fase 1 hasta completar la preparación.

## Resultado de instalación y pruebas

Ollama 0.40.19 instalado correctamente mediante winget. API /api/version verificada.
Servicio escuchando exclusivamente en 127.0.0.1:11434. Modelo qwen3:4b descargado
y verificado. GPU detectada: ejecución mixta 28% CPU / 72% GPU con contexto 2048.

La primera carga tardó 35.2 s; la petición completa 72.1 s, incluyendo procesamiento
del prompt. Generación medida: aproximadamente 31.9 tokens/s.
Las pruebas de /api/chat mostraron razonamiento en inglés y alcanzaron el límite
sin respuesta final, incluso con think=false y /no_think. Una prueba raw produjo
respuesta española correcta (17 + 25 = 42) en 3.44 s con el modelo ya cargado,
pero incluyó un cierre </think> y respuesta duplicada. Por tanto, instalación y
cómputo local verificados; configuración conversacional todavía pendiente.

Se probó un alias bmo-local con plantilla ajustada, sin resolver el problema;
se eliminó el alias. Modelfile queda como registro experimental, no como configuración
recomendada. No se descargó un segundo modelo. No se avanzó a Fase 1.

Evidencias: prueba-ollama.json, prueba-ollama-espanol.json,
prueba-bmo-local.json y prueba-ollama-raw.json.

## 2026-11-28 — Optimización de conversación

El usuario confirmó respuestas correctas de Qwen3, con esperas de 48 s y 10.8 s.
La comparación automatizada usó contexto 2048, respuestas limitadas a 160 tokens,
temperatura 0 y las mismas preguntas. Qwen3 agotó el límite sin texto final en
las tres pruebas; esto no significa que no responda con un límite mayor.

Se descargó únicamente una alternativa justificada: qwen2.5:3b (1.9 GB).
Quedó completamente en GPU: 2,085,974,179 bytes de VRAM según /api/ps.
Resultados con el modelo cargado:

| Prueba | Tiempo completo |
| --- | ---: |
| Suma 15 + 27 | 0.230 s |
| Sugerencia ante cansancio | 0.367 s |
| Petición de abrir calculadora (declina acceso) | 0.463 s |

Carga inicial más saludo: 44.1 s. La mejora de respuesta caliente no elimina
la espera de arranque. El benchmark mantiene el modelo durante 10 minutos;
la aplicación gráfica puede usar otro tiempo de permanencia. Los resultados
corresponden a peticiones locales breves, no a una conversación larga ni voz.

Se creó el modelo `bmo` con Modelfile.bmo, reutilizando los pesos de Qwen2.5
sin otra descarga. Contexto 2048 y salida máxima 160 tokens. Prueba sin mensaje
system externo: «Hola, soy BMO y 15 más 27 es 42.» en 0.595 s. No se implementó
memoria, voz ni control del equipo; es un perfil de conversación para preparar
el prototipo. Qwen3 se conserva para comparación.

Evidencias: benchmark_ollama.py, benchmark-qwen3.json, benchmark-qwen25.json,
benchmark-bmo.json, prueba-bmo-configuracion.json.

SDK Android: plataforma android-37.0, build-tools 36.0.0, platform-tools y
emulador presentes. Java integrado de Android Studio: 25.0.4. Compatibilidad
con Gradle y primera compilación pendientes; no se asume validada.
ADB funciona pero no detectó teléfonos. No se abrió ningún puerto de Ollama:
continúa exclusivamente en 127.0.0.1:11434.

Siguiente paso: probar `bmo` desde el chat de Ollama; luego completar la
verificación del entorno Android y conexión del teléfono. Fase 0 abierta.

## Conexión física del S22

Windows detecta correctamente «S22 de Eddy Santiago» y los dispositivos USB de
Samsung. El modo Transferir archivos/Android Auto funciona para la conexión física.
ADB aún muestra la lista vacía: falta habilitar depuración USB y autorizar la laptop
en el teléfono. No se cambió ninguna configuración del teléfono desde la laptop.
El usuario confirmó que el perfil bmo ya responde sin la demora anterior.

## S22 autorizado — 2026-11-28

Tras activar depuración USB y autorizar la laptop, ADB muestra el teléfono en
estado `device` (conexión autorizada y operativa). Consultas reales al teléfono:
modelo SM-S901E, Android 16, API 36, arquitectura principal arm64-v8a.
No se instalaron aplicaciones ni se modificaron archivos del teléfono.

Completado: hardware de laptop, Ollama, modelo conversacional local y conexión
USB autorizada. Pendiente para cerrar Fase 0: validar herramientas de compilación
Android con una compilación mínima; el SDK instalado y Java por sí solos no
prueban compatibilidad de Gradle. La aplicación BMO (Fase 1) aún no comenzó.

## 2026-11-28 — Inicio de Fase 1

Fase 0 completada: compilación Android mínima con Gradle 9.3.1, AGP 9.1.1,
Java integrado de Android Studio y SDK existente. La distribución de Gradle se
verificó contra el SHA256 publicado antes de extraerla. No se avanzó antes de
obtener BUILD SUCCESSFUL de la prueba mínima.

Se creó el prototipo Android nativo en `android/`, con Canvas/Java para limitar
dependencias: cara horizontal, parpadeo, estados de escucha/pensamiento/voz,
boca animada durante TTS, pulsación prolongada para opciones, entrada de texto
y descanso tras 90 s. Sin memoria permanente, cámara, activación por palabra
ni acciones de Windows.

Puente Python en `server/`: biblioteca estándar, solo 127.0.0.1:8765,
autenticación Bearer con credencial aleatoria y solicitudes limitadas.
No hay rutas de ejecución de comandos ni herramientas para el modelo.
Credencial fuera de OneDrive, en LOCALAPPDATA/BMO/private y almacenamiento
privado de la app. Comunicación USB mediante adb reverse; Wi-Fi sigue pendiente.
Se añadió `iniciar_bmo.py` y el lanzador `Iniciar BMO.cmd`.

Verificación:
- 5 pruebas HTTP del puente pasaron: autenticación, límites/roles, ausencia de
  ejecución, respuestas/errores de upstream y exclusión de consultas simultáneas.
- Petición REAL laptop → puente → Ollama: «15 más 27 es 42.» en 3.865 s,
  evidencia en qa-puente-real.json.
- Instalación real en S22 por adb install -r: Success.
- Se detectó y corrigió un cierre al iniciar por consultar WindowInsetsController
  antes de tener una vista adjunta. Posteriormente la app quedó en primer plano.
- Compilación del prototipo y lint: BUILD SUCCESSFUL, 0 errores y 3 advertencias
  (versiones más nuevas disponibles/target y orientación). Advertencia adicional
  de herramientas SDK al leer XML de paquete; no impide compilar.
- Handshake autenticado desde el propio teléfono: «Laptop conectada por USB».
- Prueba con texto introducido en la interfaz del S22: respuesta recibida y TTS
  local con estado «Reproducción completada». Voz seleccionada es-us-x-esc-local
  en esa prueba; la app permitió conversar sin mandar audio a la laptop.

Diagnóstico de voz:
El usuario concedió micrófono y estado de llamadas, pero inicialmente informó
que BMO no respondía. La consulta real de RecognitionSupport mostró únicamente
[es-US] instalado; la primera implementación pedía es-ES. Se corrigió para elegir
español instalado, se añadió límite de escucha de 16 s y diagnóstico de eventos
sin guardar audio ni transcripciones. La prueba de reconocimiento de una frase
hablada completa todavía requiere confirmación explícita.

El usuario indicó que la voz no le gustaba y no era la de BMO. Se añadieron tres
estilos locales con preescucha y preferencia guardada: Aguda y alegre (tono 1.45,
velocidad 1.04), Suave y pausada (1.25/0.90) y Natural (1.0/1.0), priorizando
una voz local es-US disponible. No se afirma que sea la voz original del personaje.

Pendientes para cerrar Fase 1: aceptación de voz y reconocimiento hablado,
prueba de pausa durante una llamada real, comunicación LAN autenticada y pruebas
de desconexión prolongada. No avanzar a Fase 2. La compilación no equivale a
aceptación completa de voz ni a mediciones de temperatura/desgaste AMOLED.

## 2026-11-28 — Cambios solicitados durante las pruebas

El usuario confirmó que el dictado y la respuesta hablada funcionan. Después
confirmó activación al decir Hola BMO y pidió continuar la conversación sin tocar
la pantalla: ventana de 15 segundos tras cada respuesta; al agotarse vuelve a
esperar Hola BMO. Se implementó el reinicio de escucha ante silencio/NO_MATCH
dentro de ese plazo. Si la persona empieza a hablar dentro de la ventana, se le
permite terminar la frase (límite de 30 s). Falta aceptación manual de varios turnos.

Se añadió Vosk Android 0.3.75 y JNA 5.18.1, solo arm64 para este S22. Modelo
vosk-model-small-es-0.42 (39 MB comprimido, 60 MB extraído), SHA256 de la descarga:
09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f.
Se usa una gramática reducida con aproximaciones fonéticas «hola vemos»,
«hola vimos», «hola vivo» para reconocer la pronunciación Bimo y un token [unk]
para rechazar otras frases. Es experimental y puede confundir expresiones
parecidas; el usuario confirmó activación y el contador registró activaciones.
No es reconocimiento de la identidad del hablante. No se guardan ni suben audios.

El detector se detiene en diálogos, al escuchar la pregunta, durante reproducción,
al salir de la app y al recibir una llamada. Puede pausarse desde opciones.
Funciona con la app visible; no hay servicio de escucha con pantalla bloqueada.
Se mantiene el descanso de pantalla. Una observación inicial mostró unos 209 MB
PSS y 32.5 °C de batería mientras cargaba por USB; NO es prueba térmica prolongada.

### Voz de referencia del usuario

Se recibió WhatsApp Video 2026-11-28 at 2.16.12 PM.mp4 (118.37 s, AAC estéreo
44.1 kHz). Se preservó el original. Se inspeccionaron fotogramas: el montaje
contiene varios personajes; se tomó el fragmento 0.3–8.8 s donde habla BMO.
Copia de referencia: LOCALAPPDATA/BMO/private/voice/referencia-bmo.wav,
PCM s16 mono, 24 kHz, 8.5 s; filtrado a 85–10000 Hz y normalización de nivel.
El fragmento puede conservar música/fondo: no se afirma separación de fuentes.

Se instaló FFmpeg Essentials 9.0.2 mediante winget (hash verificado por winget).
El script de onboarding del toolkit falló al lanzar npm en Windows; se usó
FFmpeg nativo para extracción (no representada por el toolkit de audio) y se
verificó después la referencia con el script environment/inspect.mjs y FFprobe.

Clonación local: entorno Python 3.11.15 aislado en LOCALAPPDATA/BMO/voice-env,
PyTorch 2.6.0 CPU y chatterbox-tts 0.1.7. Se corrigió la dependencia pkg_resources
con setuptools 80.9.0 para mantener el marcador de agua Perth operativo.
Modelos/cachés quedan fuera de OneDrive. El audio no se subió a Hugging Face;
solo se descargaron código y pesos públicos. CPU elegida para evitar competir
con Ollama en los 4 GB VRAM.

Primera muestra real condicionada: outputs/bmo-voz-prueba.wav. Modelo multilingual
V2: carga 9.45 s y generación 40.50 s para 4.74 s de audio. JSON adjunto con métricas.
El usuario la escuchó y pidió suavizarla, corregir el acento que percibe de España
y acercarla más al personaje. No se considera aceptada.

Se añadió /speech autenticado con salida WAV y selección de voz de referencia en
la app. 7 pruebas HTTP pasaron, incluyendo autenticación/límites/error y audio
binario; las pruebas unitarias usan un generador simulado. El endpoint produjo
un saludo REAL en 34.377 s (outputs/saludo-bmo.wav). Esto aún NO verifica la nueva
voz latina ni su reproducción en Android.

En curso: variante oficial Chatterbox-Multilingual-es-mx-latam V3 y ajuste de
intensidad .25, CFG .50 y temperatura .55. Código de inferencia del Space oficial
clonado en LOCALAPPDATA/BMO/voice-source-latam, commit
0d2648c4c1637eccfa8d45c7e192a0ad8d5b1fca. Pesos regionales pendientes de verificación
final y nueva muestra. No se da por completada esta parte ni la Fase 1.

## 2026-11-28 — Selección de voz y ajuste actual instalado

El usuario rechazó la primera voz (acento percibido de España), y luego la
primera candidata LatAm por lenta/tosca. Se separó la voz del fragmento original
con UVR-MDX-NET-Voc_FT en CPU (audio-separator en un entorno independiente),
conservando el video original. Se restauró NumPy 1.26.4 en voice-env para mantener
compatibilidad; audio-env usa NumPy 2.4.6. Importaciones NumPy/Torch/ONNX verificadas.

Se compararon:
- Conversión de voz Android es-US → referencia vocal limpia: 16.55 s de generación
  para 4.26 s de audio; solo experimento, no elegido.
- Clonación LatAm V3 con referencia limpia: 26.65 s para 4.04 s de audio. El usuario
  eligió esta SEGUNDA muestra y dijo que se estaba acercando a BMO; pidió conservar
  esa base, sonar latino y suavizar más. Los dos tiempos se midieron con tareas
  en paralelo y no son un benchmark equivalente.

También pidió que BMO SIEMPRE lo trate de tú, nunca de usted. Aplicado tanto al
Modelfile persistente `bmo` (recreado sin descargar pesos) como al SYSTEM del puente.
Se añadió vocabulario latino y se evitó vosotros/voseo. Prueba real guardada en
qa/prueba-tuteo.json: respuesta con «si quieres», «te recomiendo» y sin tratamiento
formal. No se implementó memoria de conversaciones por este cambio.

Perfil adicional elegido para instalar: referencia-bmo-limpia.wav, checkpoint
oficial LatAm V3, intensidad .20, CFG .50, temperatura .55, reducción ligera de
agudos y compresión suave (sin cambiar el tono ni duración mediante ese procesado).
Seseo explícito para el sintetizador (c ante e/i y z → s). El texto mostrado al
usuario conserva la ortografía; no se presenta esto como garantía de acento perfecto.
Se explicó al usuario que no se puede prometer una réplica idéntica.

Nueva muestra real por el endpoint autenticado:
outputs/bmo-voz-latina-final.wav, 24 kHz mono PCM, 3.64 s; 38.217 s incluyendo
la carga inicial del motor. JSON adjunto. Saludo fijo actual generado y guardado
en LOCALAPPDATA/BMO/private/voice/saludo-bmo-latino-final-v1.wav. Recuperación
cacheada medida: 0.030 s (sin contar transporte Android ni reproducción).
El resto de las respuestas no se cachea ni se persiste en el servidor.

Se corrigió un fallo intermitente de las pruebas HTTP en Windows: cerrar una
petición no autorizada con cuerpo sin consumir podía ocultar el 401 mediante
un reset TCP. Se drenan cuerpos rechazados pequeños y acotados. 7 pruebas pasaron
tras la corrección, incluida una ráfaga de solicitudes no autorizadas.

Último APK: assembleDebug + lintDebug exitosos, 0 errores y 5 advertencias
(versiones nuevas, target/orientación y falta de ABI ChromeOS, fuera del alcance
S22 arm64). Instalación en el teléfono: Success. La app selecciona el perfil de
referencia solicitado; no se requiere cambiar voz manualmente esta primera vez.
Se añadió una segunda comprobación de llamadas/estado de actividad antes de
iniciar MediaPlayer, para no reproducir si el contexto cambió durante la preparación.

Observado en el S22 tras instalar: wake_count=1, voz de referencia reproduciéndose;
después, dictado con «Texto recibido», respuesta del modelo recibida y generación
de voz de referencia en curso. Evidencia sanitizada en qa/estado-s22-voz-referencia.json.
Solo se guardan estados/capacidades, no el texto ni audio del usuario.

Fase 1 continúa abierta para la valoración perceptiva final, prueba de varios
turnos de 15 s, interrupción por llamada real y Wi-Fi seguro. La voz clonada
es funcional pero añade espera apreciable en CPU; no se ha prometido latencia
instantánea ni clonación idéntica. La siguiente fase no comenzó.

## Comparación adicional basada en el video

Se generaron bmo-video-natural.wav y bmo-video-expresiva.wav con la referencia
vocal separada del video proporcionado, sin subirla a servicios externos.
Generación GPU: 8.27 s para 5.08 s y 8.87 s para 5.80 s de audio.
La semejanza sigue pendiente de evaluación del usuario; no se sustituyó el
perfil del teléfono por una muestra aún no elegida. Se documentó la aceleración
GPU y el uso de CPU para Ollama; fase 1 sigue abierta.

## Revisión con tres videos nuevos — 28 de noviembre

Solicitud: dar más intención y naturalidad, español latino neutro de doblaje,
cercano al mexicano sin modismos nacionales. Siempre trato de tú.
Se revisaron los tres videos adjuntos (8.20, 17.45 y 10.86 s) mediante imágenes
muestreadas y transcripción local. Se separaron voces MDX y seleccionaron 6.5,
9.2 y 6.4 s; referencia combinada de 22.4 s en orden 2/3/1, fuera de OneDrive.
Los originales permanecen intactos. No se entrenó un modelo nuevo.

Perfil activo: referencia-bmo-3videos-v2.wav, expresividad .20, CFG .25,
temperatura .55, CUDA T3 FP16/audio FP32 20 pasos. Muestra real del puente
outputs/bmo-latino-neutro-3videos.wav: generación 7.78 s, audio 3.88 s.
Saludo nuevo: 6.02 s de generación, 3.16 s de audio; repetición en caché 0.006 s.
La transcripción recuperó el texto completo de ambos audios y no se detectaron
muestras PCM saturadas. Son verificaciones de claridad, no aceptación del parecido.
Las métricas de embedding de las comparaciones tampoco certifican identidad.

Se ajustaron SYSTEM y Modelfile.bmo para responder al contexto antes de preguntar,
sin repetir saludos, nombre ni invitaciones a jugar. Alias bmo recreado.
Tres conversaciones sintéticas mostraron tuteo y continuidad; 8 pruebas HTTP
pasaron. BMO se abrió nuevamente en el S22 con el perfil de referencia.
Evidencia: qa/perfil-activo-3videos.json, qa/inteligibilidad-perfil-activo.json,
qa/conversacion-neutra-3videos.json. La valoración perceptiva sigue pendiente.

## Matiz infantil de robot pequeño — 28 de noviembre

El usuario valora mayor semejanza y aclara que BMO es un robot con voz de niño.
Se conservó referencia-bmo-3videos-v2.wav y CFG .25/temperatura .55. La intensidad
subió de .20 a .28 para probar más expresividad. small_robot_audio eleva medio
semitono por remuestreo (aprox. 2.8 % menos duración) antes del suavizado, sin
vocoder, ruido ni distorsión. No se afirma que una elevación de tono por sí sola
replique una voz infantil ni la identidad del personaje.

Muestra real: outputs/bmo-robot-pequeno.wav, generación 7.36 s/audio 3.50 s.
Saludo actualizado propio del perfil: saludo-bmo-robot-pequeno-v1.wav,
generación 5.95 s/audio 3.07 s. La referencia y los audios anteriores permanecen
conservados para comparación. 8 pruebas HTTP pasaron. Evidencia de síntesis en
qa/perfil-robot-pequeno.json y de inteligibilidad en qa/inteligibilidad-robot-pequeno.json.
La semejanza y el matiz perceptivo siguen pendientes de evaluación del usuario.

## Comparación de timbre e identidad — 28 de noviembre

El usuario pide más parecido con la voz original; confirma que la manera de
expresarse también necesita trabajo, pero aclara que es un ajuste aparte.
Se mantiene separada esa petición de personalidad/redacción. No se modificó SYSTEM.

Se generaron cinco variantes con voice/afinar_identidad.py y --fino: referencias
continuas 1/2, expresividad .35/.50, y ajustes leves de CFG/temperatura sobre
la referencia combinada actual. Evidencia en qa/afinacion-identidad*.json.
Las referencias continuas y mayor exageración no mejoraron la media de similitud
de embedding frente a la muestra activa (0.881); esta métrica no mide el parecido
perceptivo, no es porcentaje de clonación y una frase no prueba generalización.
Dos variantes de referencia 2 dieron transcripción 'acá y' en lugar de 'aquí'.
Las variantes finas recuperaron la frase esperada sin saturación; la referencia 1
ligera también se transcribió correctamente. Se conservan para comparación auditiva.

No se cambió el perfil activo por una alternativa sin mejora demostrada. Se
restauró el puente GPU y se abrió BMO otra vez en el teléfono. Muestras para la
comparación del usuario: bmo-identidad-fina.wav y bmo-identidad-ligera.wav.
La estimación pYIN de registro se guarda en qa/registro-voz-referencias.json;
los pocos cuadros fiables impiden sacar conclusiones firmes del tono mediano.
Sigue pendiente la evaluación del parecido y, por separado, el ajuste de expresión.

## Corrección del usuario: variantes descartadas

El usuario indicó que las dos últimas muestras se alejaron más de la voz original.
Se descartan bmo-identidad-fina.wav y bmo-identidad-ligera.wav como dirección de
ajuste. No se habían aplicado al teléfono: sigue activo el perfil de
bmo-robot-pequeno.wav (referencia combinada v2, expresividad .28, CFG .25,
temperatura .55 y medio semitono). Se verificó el proceso del puente activo.
No interpretar las métricas automáticas como aceptación perceptiva. La base
anterior solo se parece en ciertos momentos según el usuario; sigue sin estar
aceptada como réplica. El ajuste de forma de expresarse continúa separado.

## Auditoría y laboratorio RVC autorizado — 28 de noviembre

El usuario rechazó seguir con pitch/velocidad y pidió auditoría, RVC, importación,
entrenamiento y laboratorio independiente, sin pago ni integración sin aprobación.
Confirmó que solo tiene los videos, sin modelo RVC ni grabaciones autorizadas.

Auditoría: Chatterbox sí condiciona por voz de referencia (zero-shot), pero no se
entrenó un modelo específico de BMO. El perfil activo además aplica medio semitono;
ese postprocesado no es clonación ni demuestra mayor parecido. Se documenta sin
ocultarlo en AUDITORIA_VOZ.md. No se cambió voice/engine.py, servidor, Android ni Ollama.

Se implementó voice_lab: interfaz local 8766, credencial propia, importación de
.pth exportados RVC v1/v2 ContentVec HiFi-GAN y .index opcional, autorización y
procedencia, inspección weights_only y arquitectura cargable, hashes, validación
de dimensión FAISS. Conversión neuronal RMVPE con pitch 0/autotune off/formantes off.
A/B referencia/origen/resultado, métricas y valoraciones. Entrenamiento nuevo con
WAV/FLAC autorizados, separación reproducible 80/20 por archivo, rechazo de duplicados,
perfil 32 kHz/batch 1/checkpointing, cancelación de árbol del trabajo y registros.
No hay endpoint para integrar ni ejecutar órdenes arbitrarias. Datos privados
fuera de OneDrive; ninguna referencia se sube a un servicio de voz.

Motor Applio fijado a b04a24baec709cbfac1e4bb9e960dde730906b62, entorno Python 3.11
Torch 2.6.0 CUDA 12.4 separado y dependencias congeladas. Recursos base oficiales
ContentVec, RMVPE y G/D32k descargados con hashes SHA256 comprobados. No son BMO.

HP Victus comprobada: i5-11400H 6/12, RAM 23.6 GiB, RTX3050 Laptop 4GB. CUDA
matmul correcto. Prueba real con fixture de pesos base MIT e índice artificial:
CPU caliente 3.49 s/GPU caliente 1.72 s por 3 s de audio, pico RVC 1005 MiB CUDA.
No incluye TTS/ASR/chat ni certifica identidad. qa/rvc-smoke.json.
Prueba técnica de entrenamiento CPU con seis copias de 3 s de TTS Android:
preprocesado 7.11 s, extracción 18.72 s, una época/6 pasos 45.58 s; exportó .pth
más .index. Solo plumbing, no modelo útil de personaje. qa/rvc-training-smoke.json.
Entrenamiento GPU prolongado no probado; guardia de VRAM libre, sin cerrar BMO.

Se corrigió un fallo real de ocultación CUDA CPU en Windows y una carrera al
mostrar resultados antes de liberar el trabajo. 11 pruebas del laboratorio pasaron,
incluida carga/importación/conversión/valoración HTTP real. 8 pruebas BMO pasaron.
Health real BMO: ok, usb-loopback, voz CUDA preparada. Se revisó interfaz en Chrome.
Guía desde cero: voice_lab/GUIA_DESDE_CERO.md. Lanzadores Instalar/Iniciar laboratorio
RVC.cmd. Ninguna voz nueva integrada; calidad/parecido/pronunciación/expresividad
de RVC con la voz objetivo pendientes de material autorizado y evaluación del usuario.

## Propuesta de voz propia de compañero curioso — 29 de noviembre

El usuario dejó aparte la búsqueda de réplica y pidió escuchar la voz propia
propuesta: juvenil/andrógina, cálida, curiosa, con carácter de pequeño robot.
Se generó una muestra independiente con voice/muestra_voz_propia.py, usando
Chatterbox LatAm y la referencia sintética offline de Android ya existente.
No se usaron grabaciones del personaje ni se aplicaron cambios de pitch o velocidad.
La muestra y parámetros quedan en outputs/bmo-companero-curioso-v1.wav y .json.
La comprobación de texto y saturación queda en qa/voz-propia-curiosa-v1.json.
No se modificó ni integró el perfil de voz de BMO; es una propuesta para escuchar.

## Voz propia aprobada y activada — 29 de noviembre

El usuario respondió «si me parece esa vos» a bmo-companero-curioso-v1.wav.
Se activó el perfil elegido: referencia sintética offline Android, Chatterbox
LatAm .40/.40/.60, 4 hilos, semilla 17 antes de carga y restauración de RNG
posterior a la carga para reproducir el muestreo. Solo soften_audio, sin pitch ni
velocidad artificial. Se conserva el perfil anterior (parámetros y audios) en
LocalAppData/BMO/private/voice como respaldo. No se integró RVC.

Prueba real HTTP: para el texto de la muestra, el WAV servido es idéntico byte por
byte al aprobado. Generación 9.31 s/audio 6.56 s. Saludo propio 3.62 s/audio 2.24 s;
respuesta cacheada 0.017 s. Evidencia qa/activacion-voz-aprobada.json.

8 pruebas HTTP pasaron. Android assembleDebug/lintDebug correctos; solo se cambió
la etiqueta de la cuarta voz a Compañero curioso · laptop, preservando su id y
selección. Instalación Success, app abierta en S22; diagnóstico confirma perfil
seleccionado, micrófono y llamadas autorizados, reconocimiento es-US y wake activo.
No se alteraron conversación de 15 s, tuteo, Ollama ni laboratorio RVC.

## Reparación y recuperación USB — 29 de noviembre

El usuario indicó que BMO no respondía. ADB tenía teléfono autorizado pero ninguna
redirección activa; diagnóstico: Sin respuesta de la laptop / Texto recibido.
Puente localhost8765 y voz estaban listos. Se restituyó el enlace y se verificaron
/chat 200 (7.98 s, prueba sintética listo) y /speech 200 (saludo cacheado 0.002 s).

El usuario pidió detectar automáticamente desconectar/reconectar el cable.
Se implementó server/usb_guardian.py: proceso oculto stdlib, singleton con lock de
Windows, target privado del teléfono vinculado y comprobación/reparación cada 3 s.
El lanzador lo inicia sin duplicarlo. Solo usa adb -s <teléfono> para get-state y
reverse tcp:8765; espera si no está autorizado, no copia tokens ni reinicia apps.
No se creó autostart en Windows; al reiniciar la laptop se usa Iniciar BMO.cmd.

13 pruebas pasaron (8 puente + 5 USB), incluyendo desconexión/reconexión simulada,
unauthorized, timeout, aislamiento de puerto y serie válida. Prueba real con
eliminación de la redirección dos veces: recuperación en 1.97 y 2.77 s, PID de app
sin cambios y singleton comprobado. No se desconectó físicamente el cable.
Evidencia qa/reconexion-usb-automatica.json. Perfil Compañero curioso conservado.

## Respuestas directas y demora — 29 de noviembre

El usuario pide que BMO resuelva preguntas y peticiones de texto, sin repetirlas
ni devolverle el encargo, en general y no solo al pedir historias.

Se separó la conducta en server/behavior.py: respuesta directa, preguntas solo
por datos esenciales, redacción creativa permitida frente a acciones externas no
implementadas. Una petición de cuento usa un contexto narrativo específico para
no quedar limitada a una frase. Definiciones de cuento/historia no se fuerzan a
ficción. Si el resultado es eco literal o una delegación creativa clara, se hace
un solo reintento; no se entrega un segundo eco como respuesta válida.
Modelfile.bmo se sincronizó y recreó con el mismo modelo Qwen2.5 3B.
Se corrigieron operaciones binarias numéricas simples con Decimal, sin eval ni
órdenes del sistema; se detectó que el modelo había contestado 32 a 15+27.
No significa que el modelo nunca vaya a equivocarse en otros conocimientos.

Demora: caso inicial con 85 caracteres: Ollama ~2.1 s y síntesis ~9.08 s para
6.04 s de audio. La mayor espera era la preparación completa de voz, no el USB.
Ahora el cliente divide sin perder contenido (primero <=110, después <=140 chars),
reproduce el primer WAV y prepara los siguientes durante la reproducción. Solo
abre la escucha de 15 s al acabar toda la respuesta. Cancelación/llamadas descartan
pendientes, y fallback habla solo lo restante cuando falla una descarga.
La voz aprobada conserva parámetros/timbre; nuevo calentamiento de kernels al
iniciar sin alterar el estado RNG. El WAV de la muestra aprobada volvió a coincidir
byte a byte después del calentamiento. Ollama también se precarga y permanece
30 min, en vez de 10 min. Se añadieron métricas sin texto a diagnostics.json.

Se probó num_gpu=8 para texto: ocupó ~680 MiB adicionales con poca mejora.
Se restauró num_gpu=0, conservando GPU para la voz. No se cambió el motor de voz
ni se redujeron pasos del decodificador para fingir una mejora de rendimiento.

18 tests Python pasaron. Pruebas Java verifican límites, conservación de texto,
Unicode y que la muestra aprobada siga en un solo fragmento. assembleDebug,
assembleDebugAndroidTest y lintDebug correctos. Ensayo instrumentado real S22:
cuento recibido y 5/5 fragmentos reproducidos, voz propia, sin escuchar entre
fragmentos; el plazo de 15 s empezó al terminar. Se retiró el APK de test.
El ensayo coexistió con consultas sintéticas: sus 24.1 s de primer audio no son
un benchmark de reposo. qa/historia-telefono-fragmentos.json. Las nuevas mediciones
HTTP separadas están en qa/latencia-final-respuestas.json y los casos de texto en
qa/respuestas-directas-final.json. La síntesis sigue añadiendo segundos y una
historia completa tarda más que una respuesta corta: no se promete instantaneidad.

Medición final separada (sin otras consultas de prueba simultáneas): respuesta
corta RAM, texto 1.11 s + voz 7.25 s = 8.36 s de audio listo; historia completa,
texto 11.14 s + primer fragmento 9.02 s = 20.15 s, 7 fragmentos. Excluye dictado
y preparación de MediaPlayer. Es una observación puntual, no límite garantizado.
El WAV de la muestra aprobada siguió idéntico byte por byte tras el calentamiento.
BMO quedó abierto, voz CUDA lista y enlace USB activo. Ver qa/latencia-final-respuestas.json.

## Texto y voz en paralelo — 29 de noviembre

El usuario autorizó implementar streaming y acortar respuestas según petición,
conservando voz aprobada. Se añadió /chat_stream autenticado con NDJSON y soporte
real de streaming de Ollama; /chat y /speech siguen disponibles. Fragmentos de
texto de hasta 80 caracteres al inicio y 130 después, preferencia por frases,
conservación de contenido, límite de respuesta y marcador final explícito.
Un eco o delegación clara se retiene antes de publicarlo y tiene un solo reintento.
La desconexión cierra el flujo del modelo y errores parciales se notifican.

La app usa un ejecutor separado de voz: solicita el WAV del primer fragmento
mientras el trabajador de texto continúa leyendo. Finaliza la escucha solo al
terminar toda la secuencia. Protección por generación, cancelación de conexiones,
limpieza de archivos pendientes/cola, fallback nativo para el texto restante y
aviso de respuesta recortada. No se cambió pitch, velocidad, referencia ni parámetros
de voz. La forma larga sigue disponible cuando el usuario pide detalle.

Perfiles: respuesta normal breve (80 tokens), cuento completo (224), creación (192)
y detalle explícito (320). Saludos/identidad y cálculos binarios acotados evitan el
modelo de texto. Se permite guardar WAV únicamente de cuatro frases fijas en
voice/phrases.py; ningún audio de conversación se persiste. Caché inicial diferida,
precargada ahora para esas cuatro frases. USB guardian y permisos sin cambios.

Pruebas en S22, desde ask(texto reconocido) hasta primer audio, sin dictado:
- primer «¿Cómo estás?»: 4.250 s; texto 0.026 s, síntesis 4.043 s;
- repetición de esa frase fija: 0.056 s; WAV servido en 0.012 s;
- pregunta sencilla sobre días de la semana: 5.119 s; texto 1.191 s;
- historia de robot/estrella: 8.891 s; primer fragmento de texto 1.732 s,
  texto completo 5.549 s. Síntesis arrancó antes de terminar el texto, 4/4 WAV
  reproducidos y plazo de continuación de 15 s solo tras el final.
Son ensayos puntuales, no cuotas ni máximos garantizados. El cuento anterior se
había medido en ~20 s hasta el primer audio; cambian extensión adaptativa y pipeline.
Evidencia: qa/stream-telefono-resultados.json y registros por caso.

Cancelación real de la actividad durante transmisión: CANCEL_OK, sin voz activa
ni WAV temporales pendientes tras la espera de comprobación. Se instalaron APK
principal y de test para verificarlo; el APK de test se retira al finalizar.
29 pruebas Python pasaron, incluidas transmisión antes del final, síntesis HTTP
concurrente, cierre de generador al cancelar, error parcial, eco retenido, perfiles,
límites de salida y caché solo de frases predefinidas. assembleDebug/lintDebug y
APK de instrumentación correctos. No se modificaron modelo, RVC ni activador.

## 2026-11-29 — Expresiones y comportamiento local

Ampliación instalada en el S22. Neutral conserva las primitivas y proporciones
previas; comparación visual del Canvas en qa/face-neutral-comparison.png. Veinte
expresiones interpoladas, mirada, parpadeo variable, respiración, bostezo,
sueño/despertar, rubor y juego táctil. Motor local de seis estados simulados,
gestos espontáneos silenciosos configurables y pausa al salir. No llama a Ollama
para gestos espontáneos. Voz aprobada y motor de voz sin modificaciones.

La boca usa RMS PCM16 cada 20 ms y posición real de MediaPlayer, incluidos
silencios; sin fonemas ni oscilación inventada para el respaldo TTS de Android.
Laboratorio independiente con las veinte expresiones, intensidad, voz actual y
reproducción de WAV local con movimiento por energía. El laboratorio pausa BMO,
limpia temporales al salir y permite el apagado normal de pantalla.

Ollama devuelve JSON con texto, emoción, intensidad y animación; decodificador
incremental separa exclusivamente text para TTS. Metadatos inválidos vuelven a
neutral. Se conserva streaming de texto/voz, caché fija, seguimiento de 15 s,
permisos, pausa en llamadas y guardián USB. JSON Schema forzado perjudicó la
narración en ensayos; se eligieron modo JSON, ejemplos y validación local. El
modelo elige emociones imperfectamente; no hay una petición adicional por gesto.

Actividad: ejecutable en primer plano mediante Windows (sin títulos ni capturas),
señal de música activa de Android o declaración explícita de la persona. Señales
caducan a 20 s. No se inventan contenido, puntuaciones ni pulsos de audio externo.
Recordatorio visual local, uno pendiente, 1–180 min, guardado en preferencias;
se entrega con la app abierta o al volver, sin prometer alarmas de segundo plano.

Doble toque juguetón; deslizar abajo silencia 10 min y arriba restaura. Bajo
consumo configurable y automático según ahorro Android, térmica y temperatura
de batería; paleta OLED oscura opcional, brillo limitado y reposo previo de 90 s.
Diagnóstico periódico limitado a cada 30 s para evitar escrituras cada tick.

Validación: 37 pruebas Python, BEHAVIOR_PCM_OK de Java y compilación/lint sin
errores (16 avisos). Cinco casos en S22: expressions, greeting, short, story y
cancel pasaron. Se observó muestreo real del PCM, silenciamiento/restauración,
aislamiento del laboratorio, cuatro fragmentos completos de cuento y cancelación
sin WAV pendientes. Entradas solo sintéticas. APK de test retirado al finalizar.
Resultados: qa/expressions-phone-results.json. Saludo fijo 79 ms al primer audio;
pregunta breve 6.037 s; cuento 9.739 s, cuatro frases, expresión happy. Son
ensayos puntuales, no máximos; aproximadamente 1 s más que ensayos anteriores,
con texto y carga variables. El procesamiento de voz sigue en paralelo.

Estado final: health ok, voz CUDA lista, app abierta, «Esperando Hola BMO»,
guardián USB conectado. qa/expressions-health-final.json no contiene credenciales.
Gfxinfo de una ventana breve de arranque: 131 frames, p50 13 ms, p95 16 ms,
7 frames tardíos (5.34 %); no es un ensayo prolongado ni medición de batería.
Guía de gestos, señales reales, consumo y límites: EXPRESIONES.md.

## 2026-11-29 — Panel de Windows y recuperación USB

Instalado panel horizontal con metadatos y portadas reales de GSMTC, colores
extraídos, actividad por procesos y movimiento por WASAPI. Conversación y boca
por PCM conservadas; voz sin modificaciones. Observador separado del entorno de
voz. Extensión de navegador preparada, no instalada. Detalles y límites:
WINDOWS.md. La validación completa con YouTube y juegos sigue pendiente.

Se diagnosticó una caída de ADB pese a cable y controlador presentes. El arranque
implícito excedía el plazo corto y terminaba antes del ACK. Se separó el arranque
del daemon con plazo de 25 s y backend USB nativo; el guardián recupera el enlace
sin reiniciar BMO. Prueba real: 3059 ms al retirar el puerto, 8532 ms al detener
ADB, mismo PID de la app en ambos casos (qa/usb-recovery-real.json).

Prueba real Windows+voz aprobada en instrumentación: panel visible, portada real
cargada, 24 muestras de boca y respuesta completa. Primer audio 10.999 s en ese
ensayo, no una promesa de latencia. 45 pruebas Python del servidor y dos de
señales/imagen pasaron; assembleDebug, assembleDebugAndroidTest y lintDebug sin
errores. No equivalen a los quince escenarios reales completos.

## 2026-11-29 — Fase 2.1: animación autónoma

Instalado AnimationEngine Java independiente del dispositivo: canales acotados
de posición, escala, rotación, mirada, parpadeo variable/doble y expresiones;
secuencias de exploración, curiosidad, sonrisa, risa, confusión, entusiasmo,
relajación, concentración, bostezo y somnolencia. Acontecimientos reales observan
portadas y regresan al centro. Conversación y emoción explícita tienen prioridad;
boca por PCM conservada. Sin controles nuevos, sin cambiar la voz ni el servidor.

ContextRenderer separa la presentación: imágenes reales redondeadas, sombras
geométricas, degradado, dos líneas de título, jerarquía y transición conjunta de
imagen/texto, progreso y bandas reales. Un único reloj de dibujo evita que el
flujo de audio invalide la vista por encima del modo de ahorro.

Pruebas en S22: 20 s en reposo sin actividad ni inyección, 75 s con música real
y portada (repetidos tras limitar renderizado), cambio/pausa/reanudación/cierre
reales en Spotify y retorno al centro. Prioridad durante PCM de voz real y las
veinte expresiones/laboratorio correctos. Pruebas Java de prioridades/límites y
estados/PCM correctas. Compilación principal/instrumentación/lint sin errores,
22 avisos. Evidencia agrupada en qa/phase21-report.json y guía ANIMACIONES.md.

Muestra de 22 s con app normal: 132 frames en ahorro, p50 17 ms/p95 20 ms,
GPU p95 9 ms; Android janky 68.18 %, legacy 3.03 %, ambos conservados en el
informe. No es una validación a 60/120 Hz ni una medición prolongada de batería.
Prueba real de videojuego y extensión YouTube Music pendientes; no se avanzó
a otra fase. El modelo respondió erróneamente «seis» a días de la semana en
dos consultas sintéticas de audio; la corrección factual no forma parte de esta
fase y el servidor/modelo no se modificaron. APK de test retirado y app principal
restaurada, voz CUDA lista, activador y enlace USB activos.

Corrección posterior del usuario: interactuar con música/anuncios significa
caritas y movimientos, sin comentarios ni canto. Retirado el generador de
comentarios de actividad y sus opciones; las preferencias antiguas se eliminan
al iniciar. Durante música, boca en sonrisa/reposo salvo respuesta hablada de
BMO, que sigue usando PCM. Se conserva el movimiento de rostro, ojos y cuerpo.

## 2026-11-29 — Reloj y refinamiento de interfaz

Reloj Canvas de siete segmentos, formato 24 h, fecha/día españoles y zona
America/Guatemala obtenidos del reloj del dispositivo sin API. Panel oscuro
compartido entre reloj, monitor, programación, estudio y multimedia. Menú temporal
de dos columnas con modos y herramientas; conserva todas las opciones anteriores.
Automático prioriza estudio activo, multimedia/juego, editor y reloj de respaldo.
Los cambios de panel no reinician el rostro. Voz y geometría base sin cambios.

Monitor real mediante psutil cada 3 s y NVIDIA SMI cada 15 s con teléfono
suscrito; historia de 40 muestras en RAM. CPU, RAM, GPU, temperatura GPU, batería
de laptop y unidad del sistema. Temperatura CPU no disponible, señalada sin
inventarla. Proyecto/lenguaje se deducen solo de títulos de editores conocidos;
si no están identificados, se muestra esa limitación. No se leen archivos de código.

Temporizador de estudio configurable 25/5 inicial, reloj monotónico, pausa,
continuación, restauración y registro privado de hasta 30 sesiones completadas.
Cambios de fase silenciosos. Nuevas secuencias autónomas: barrido, acercamiento,
estiramiento, sonrisa suave, doble reacción, saltos, reflexión y asentamiento.
Selección tranquila en programación/estudio y sin canto ni comentarios de música.

Validación: cuatro paneles en S22 con hora/sensores reales y descenso de timer
2102 ms. Veinte expresiones y laboratorio correctos. Ensayo musical definitivo
75 s, entusiasmo autónomo, tres reacciones contextuales, 448 muestras visuales
musicales y prioridad con PCM real. Ensayos previos no aprobados: Spotify estaba
pausado y otra repetición quedó en Estudio; corregida la preparación/restauración
de preferencias de QA. No se sustituyó el audio por valores simulados.

Pruebas Java de reloj, medianoche, noche, monotónico, restauración y conteo único,
y de variedad/prioridades/límites de animación correctas. Tres pruebas de metadatos
de editor y 45 del servidor correctas; compilación/lint cero errores, 26 avisos.
La sesión de estudio de prueba no se guardó como registro personal. APK de prueba
retirado, app abierta en Automático, voz CUDA lista y enlace USB activo. No se
modificó la nueva reproducción que apareció en Spotify durante la comprobación.
Guía y límites: INTERFAZ.md. Evidencia: qa/dashboard-report.json.

## 2026-11-29 — Referencias musicales y entorno de concentración

Modo Música explícito y persistente, acceso visible en cuadrícula de seis modos
y órdenes locales para volver desde cualquier panel. Selección de la sesión
multimedia independiente de la actividad principal; descarga/caché de la imagen
que efectivamente se muestra. Ficha de cristal y abanico de imágenes/títulos
recientes reales en RAM, con respaldo cuando falta portada. Degradado único de
portada en toda la pantalla, sin división clara/oscura. Se conserva la geometría
facial y la voz; sin canto ni comentarios espontáneos.

Mayor baile por energía y transitorios reales: balanceo alternado, inclinaciones
y saltos acotados. Música a ~12 fps en ahorro / ~24 normal, con límite térmico
conservado en ~6 fps. Una muestra real de 14 s observó 164 fotogramas musicales,
rango horizontal 0.0385 del ancho, vertical 0.0239 de la altura e inclinación
6.84 grados. Los límites geométricos y prioridades del director pasaron Java.

Concentración usa la foto proporcionada completa como entorno, adaptada al
formato horizontal preservando la zona inferior. Cara compacta arriba a la
izquierda, trazos claros sobre foto, sin bloque de color y conservando gestos.
Temporizador tipográfico grande y progreso mínimo. Monitor con cifras ~1.8 veces
mayores, más área de lectura y gráficas ampliadas, mismos datos reales.

La primera comprobación de UI se detuvo al encontrar una sesión de estudio
personal activa, sin alterarla. Se adaptó QA para observarla y preservarla.
Pasaron comprobación de foto, navegación concentración→música, menú Música,
reloj/sensores reales y animación activa entre paneles. Ver referencia-ui en qa e
INTERFAZ.md para evidencia y límites. No se cambió la canción ni la sesión del usuario.
