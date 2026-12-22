# Laboratorio de voz RVC, desde cero

Este laboratorio ya está instalado en esta Victus. No sustituye la voz de BMO.
No usa API de pago y no sube audio a servicios. Para instalarlo de nuevo se necesita
Internet para descargar dependencias y recursos base; después la conversión y el
entrenamiento se ejecutan localmente.

## 1. Entender qué necesitas

RVC necesita dos cosas distintas:

1. **Audio de origen:** tú hablando o una voz TTS local leyendo la frase. Define
   palabras, pronunciación, pausas y buena parte de la expresión.
2. **Modelo de voz de destino:** un .pth entrenado con grabaciones de la voz
   autorizada. Transforma el timbre del audio de origen mediante una red neuronal.

Un .index opcional recupera características acústicas de los ejemplos del modelo.
Sin .index sigue habiendo conversión neuronal; la influencia del índice pasa a cero.
No basta con renombrar un WAV como .pth. Tampoco basta con subir el pitch.

Si quieres un estilo cercano a BMO latino, necesitas material o un modelo cuyo
uso esté autorizado para ese propósito, o una interpretación original autorizada
con ese estilo general. Los videos que enviaste sirven de referencia auditiva,
pero su mera posesión no confirma autorización para entrenar con ellos.

## 2. Conseguir un modelo compatible

Solicita al autor del modelo:

- El **.pth exportado para inferencia**, RVC v1 o v2, con vocoder HiFi-GAN
  convencional y codificador ContentVec. Esta versión no admite RefineGAN,
  MRF HiFi-GAN, modelos ONNX ni codificadores personalizados.
- Su .index, si lo tiene: debe corresponder a ese mismo entrenamiento.
  Prefiere el índice con vectores añadidos, habitualmente `added_...index`.
- Quién lo entrenó, con qué permiso se usó la voz y qué usos permite. Guarda
  su enlace o documento de autorización. Que esté publicado no basta para deducirlo.

Puedes localizar modelos en repositorios del autor o Hugging Face, pero comprueba
la procedencia antes de descargarlos. No ejecutas instaladores .exe, scripts ni
notebooks entregados junto al modelo. Si el autor solo tiene checkpoints G_ y D_,
pídele la exportación de inferencia. La extensión .pth por sí sola no identifica RVC.

Los pesos descargados por el instalador de este laboratorio son **recursos base**:
ContentVec, RMVPE y generador/discriminador iniciales para 32 kHz. No son una voz
entrenada de BMO. No se ha encontrado ni importado una voz autorizada del personaje.

## 3. Abrir e importar

1. Haz doble clic en **Iniciar laboratorio RVC.cmd**, en la carpeta BMO.
2. Se abre una página local en `127.0.0.1:8766` con acceso privado. No copies su
   enlace completo a otras personas. Si abres solo la dirección sin acceso, vuelve
   a usar el lanzador. BMO sigue usando su propio puente en 8765.
3. En **Importar modelo autorizado**, escribe un nombre, selecciona .pth y .index
   opcional, indica la procedencia/licencia y confirma tu autorización de uso.
4. Pulsa **Importar y validar** y consulta el trabajo. Se comprueban formato,
   versión, pesos necesarios, arquitectura cargable, frecuencia, dimensión del
   índice y hashes. La validación no certifica que los dos archivos pertenecen a la
   misma voz ni la legitimidad de su procedencia: eso lo confirma el autor.
5. El modelo aparece en el selector al terminar. Los originales no se modifican;
   el laboratorio hace copias en su carpeta privada.

El lector utiliza `torch.load(weights_only=True)`, sin permitir pickle arbitrario.
También limita tamaño y ejecuta la inspección en un proceso separado. Esto reduce
riesgos, pero no convierte un archivo malicioso en fiable: importa solo modelos
de procedencia conocida, incluido el .index nativo FAISS.

## 4. Preparar un audio y escuchar una conversión real

1. Graba una frase clara en español neutro o expórtala con un TTS offline.
   Puedes usar un WAV local; también se admiten FLAC, MP3, M4A, OGG y MP4 para
   audición/conversión. Se usa una copia mono de hasta los primeros 120 s.
2. En **Cargar audio para comparar**, prepara el origen. Opcionalmente carga un
   fragmento de referencia para escucharlo al lado. Esa referencia no entrena nada.
3. Selecciona el modelo. Empieza con **CPU**, para conservar recursos de BMO.
4. Deja influencia del índice en 0.3. Si no hay índice, se fuerza 0. Un índice muy
   influyente puede introducir artefactos; compara 0, 0.3 y 0.5 antes de concluir.
5. Pulsa **Convertir y medir dos pasadas**. El pitch permanece en **0**;
   autotune y modificación de formantes están desactivados.
6. Escucha referencia, origen y resultado RVC. Cada reproducción mantiene su
   volumen real; ten en cuenta diferencias de nivel al valorar timbre/calidad.
7. Si el trabajo falla, usa **Ver registro**. Si tarda demasiado, **Cancelar trabajo**
   termina solo ese trabajo y sus procesos de entrenamiento, nunca BMO.

RVC conserva mucho de la interpretación del origen. Para una voz de robot pequeño
con carácter infantil, una lectura cálida, curiosa y ligera ayuda más que hacer
agudo un origen plano. No fuerces balbuceos, regionalismos o grititos si la referencia
no los tiene. La forma de redactar las respuestas de BMO es otro ajuste separado.

## 5. Evaluar antes de decidir

Usa las mismas frases y, si puedes, el mismo texto que una referencia autorizada.
Un pequeño conjunto útil de frases originales:

- Neutra: «Estoy aquí contigo. Cuéntame, ¿cómo te fue hoy?»
- Pregunta: «¿Qué crees que hay detrás de esa puerta?»
- Alegre: «¡Lo conseguimos! Quiero intentarlo otra vez.»
- Tranquila: «Podemos descansar un momento y seguir después.»
- Pronunciación: «Gracias por ayudarme. La computadora está cerca de la ventana.»

Puntúa **por separado** de 1 a 5: calidad (ruidos, metalizado, cortes), pronunciación
(palabras/consonantes y acento), timbre (color de voz, no solo altura) y expresividad
(pausas, intención, variación). Anota palabras y segundos donde cambia de voz.
Guardar una valoración no integra ni aprueba automáticamente una voz para BMO.

El informe muestra duración, pico, RMS y muestras saturadas. Informa dos tiempos:
primera pasada con carga de modelos y segunda con modelos ya residentes. RTF es
tiempo de conversión dividido entre duración del origen: menor de 1 significa que
esa conversión tardó menos que el audio. El proceso del laboratorio se reinicia por
trabajo, así que la segunda pasada no es la latencia garantizada al pulsar convertir.
Ni esos números ni un embedding certifican semejanza con el personaje.

## 6. Entrenar un modelo personalizado autorizado

1. Reúne grabaciones de **una sola voz** con autorización para entrenamiento.
   Una persona puede interpretar una voz original de robot pequeño sin copiar una
   identidad vocal ajena. Conserva su permiso y condiciones de uso.
2. Prepara, como objetivo inicial, 10–20 minutos de voz **limpia y variada**:
   preguntas, afirmaciones, alegría suave y frases tranquilas. Es una recomendación
   de partida, no un mínimo científico ni una promesa de parecido. No repitas un
   clip para simular más minutos. El importador rechaza archivos idénticos.
3. Guarda varios WAV o FLAC, mono preferiblemente, al menos 16 kHz. Usa la mejor
   fuente disponible; aumentar a 48 kHz no recupera información perdida.
   Evita música, diálogos superpuestos, eco, reverberación, susurros extremos,
   saturación y efectos. No mezcles otro hablante en la misma carpeta.
4. En **Entrenar con tus muestras autorizadas**, introduce la carpeta absoluta,
   un nombre, la procedencia y confirma tu autorización. El laboratorio copia
   y remuestrea a 32 kHz; no altera tus originales.
5. Se reserva aproximadamente 20 % de los archivos originales para validación
   con reparto reproducible. Los cortes de una toma no se reparten automáticamente
   entre entrenamiento y validación. Revisa los archivos de `holdout` y asegúrate
   de que contienen palabras/entonaciones variadas. Clips ya cortados de la misma
   toma necesitan revisión humana para evitar fuga entre conjuntos.
6. Se exige al menos 60 s en el conjunto de entrenamiento como barrera a pruebas
   accidentales; esto no significa que un minuto vaya a producir un buen modelo.
7. Elige conjunto, nombre nuevo, 30 épocas para comprobar el recorrido y CPU
   o GPU. Cada ejecución crea un experimento nuevo: no sobrescribe un modelo
   anterior ni reanuda silenciosamente otro entrenamiento.
8. El recorrido es **cortar/preprocesar → extraer F0 y ContentVec → entrenar →
   exportar .pth → construir .index → validar e importar como candidato**.
   El perfil es v2, 32 kHz, batch 1, HiFi-GAN, checkpointing y sin caché GPU.
9. En esta RTX de 4 GB, entrenar en GPU con BMO ocupando memoria puede no caber.
   El laboratorio lo rechaza si no hay memoria libre suficiente. No cierra BMO
   automáticamente. CPU es más lento; para un entrenamiento GPU conviene una
   sesión dedicada, tras cerrar las otras cargas de forma consciente.
10. Después de 30 épocas comprueba el sonido; si el dataset es adecuado, puedes
    hacer otro experimento más largo, por ejemplo 100–200. Más épocas no siempre
    mejoran: compara con validación y evita sobreentrenamiento. Esta primera
    versión no ofrece reanudar desde checkpoint ni elegir checkpoints intermedios
    en la interfaz; los archivos del experimento se conservan en disco.
11. Repite la evaluación con frases de validación que no entrenaron. No tomes
    una pérdida baja como prueba de buen timbre. Pérdida y parecido son cosas distintas.

Si se agota la memoria o aparece un error, el registro identifica la etapa. No
se anuncia éxito solo porque terminó un comando: se verifican los archivos de salida.
Puedes cancelar desde el laboratorio. Los datos quedan locales; puedes inspeccionarlos
en la carpeta que muestra la página. No hay subida automática ni publicación.

## 7. Aprobar e integrar, después

Primero escucha y aprueba un resultado concreto, indicando modelo, audio y
configuración. Solo entonces se plantea un adaptador para la voz de BMO, con
fallback y pruebas de latencia, activación y conversación. Hoy esa integración
no existe en el laboratorio y no se ha cambiado la aplicación del teléfono.

## Rutas y reinstalación

- Interfaz y adaptador: `BMO/voice_lab/`.
- Motor y entorno separados: `%LOCALAPPDATA%/BMO/rvc-lab/Applio` y `env`.
- Modelos, grabaciones, salidas, valoraciones, trabajos y experimentos:
  `%LOCALAPPDATA%/BMO/rvc-lab/data/`.
- Recurso descargado, procedencia y SHA256: `installation.json` en `rvc-lab`.
- Registros por trabajo: `data/jobs/<id>/worker.log` y `result.json`.
- Pruebas técnicas aisladas: `qa-data`, `qa-gpu-data`, `qa-training-data`.
  No son modelos aprobados y no aparecen en el catálogo normal.

Para reinstalar dependencias usa **Instalar laboratorio RVC.cmd**. Necesita Git,
uv y Python disponibles (ya están en este equipo). Se fijan revisión y versiones;
el instalador no actualiza automáticamente un motor distinto al auditado. No
descarga un modelo de personaje. Si el puerto 8766 está ocupado, no cambies el
8765 de BMO: cierra únicamente el laboratorio que ya tengas abierto o usa su lanzador.

Fuentes primarias: [Applio](https://github.com/IAHispano/Applio),
[RVC](https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI) y
[recursos base](https://huggingface.co/IAHispano/Applio).
