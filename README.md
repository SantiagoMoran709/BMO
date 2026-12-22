# Proyecto BMO

**Instalación en una computadora nueva:** [INSTALACION.md](INSTALACION.md).

Compañero digital local: la laptop ejecuta el modelo y el Samsung Galaxy S22
muestra la cara. Software y API usados: Q0.

## Estado actual

Fase 0 completada: hardware, Ollama, conversación local, USB autorizado y
compilación Android mínima verificados. Fase 1 en desarrollo y validación.
Conversación hablada y activación local comprobadas por el usuario. La Fase 1
sigue abierta para las funciones pendientes, como el transporte Wi-Fi. La voz
«Compañero curioso» ya fue aprobada e integrada; la conexión actual es por USB.

Ampliación del 29/11/2026: veinte expresiones, comportamiento local, gestos,
laboratorio independiente, sincronía de boca con el WAV real, ajustes de consumo
y recordatorios visuales locales. Uso, señales detectables y límites en
[EXPRESIONES.md](EXPRESIONES.md).

Integración de Windows: panel contextual horizontal con portadas reales cuando
el proveedor las entrega, metadatos multimedia, colores de la imagen y movimiento
por audio real. Estado de las pruebas y límites en [WINDOWS.md](WINDOWS.md).

Fase 2.1: director de animaciones autónomas, exploración, miradas a portadas,
transiciones musicales y prioridad conversacional. Uso y validación en
[ANIMACIONES.md](ANIMACIONES.md). Conserva el rostro y la voz aprobados.

Reloj de siete segmentos con hora de Guatemala sin API, menú agrupado, monitor
real de la laptop, información del editor y temporizador de estudio configurable.
En automático, el reloj ocupa el panel cuando no hay otra actividad. Uso,
órdenes de voz, fuentes de datos y límites en [INTERFAZ.md](INTERFAZ.md).

## Cómo usar el prototipo por USB

1. Mantén Ollama abierto y el S22 conectado por un cable de datos.
2. En esta carpeta, abre `Iniciar BMO.cmd`. Reconecta el puente y abre la app.
3. Di **Hola BMO**, pronunciando Bimo. Espera el saludo y luego haz tu pregunta.
   También puedes tocar la cara para activar el micrófono.
4. Mantén pulsada la cara para escribir, leer la respuesta, consultar estado,
   empezar otra conversación o descansar.
5. Concede en el teléfono los permisos de micrófono y estado de llamadas para
   usar voz; el segundo sirve para interrumpir el audio durante llamadas.

Tras cada respuesta tienes **15 segundos** para seguir hablando sin repetir
Hola BMO. Si no hablas en ese plazo, vuelve a esperar la frase de activación.
El detector funciona con la app visible; se pausa al salir o bloquear la pantalla.
Después de 90 segundos de inactividad se atenúa y permite apagar la pantalla.
Las animaciones se detienen al salir de la app. Estos cuidados no son una
medición de desgaste AMOLED ni de temperatura.

## Qué está implementado

- APK nativo horizontal, con cara dibujada y parpadeos.
- Boca según la amplitud del WAV real de la voz elegida, sin sincronización por fonemas.
- Estados visuales de escucha, espera, habla, descanso y error.
- Chat autenticado con el modelo local `bmo`, basado en Qwen2.5 3B.
- Contexto breve solo en RAM; no existe memoria permanente todavía.
- Dictado mediante el servicio on-device de Android, sin fallback a la nube.
- Selección de voz española declarada offline por Android.
- Activación experimental Hola BMO con Vosk local; puede pausarse desde opciones.
- Continuación de conversación durante 15 segundos después de cada respuesta.
- Voz personalizada aprobada «Compañero curioso», sintetizada localmente en la laptop.
- Trato de tú y vocabulario de español latinoamericano en el modelo y el puente.
- Pausa de voz al salir, perder foco de audio o recibir estado de llamada.
  La interrupción durante una llamada real todavía requiere una prueba manual.

El idioma de dictado instalado en este S22 es **es-US**. La aplicación selecciona
un idioma español instalado. Si falta el servicio o los datos locales, se
puede escribir; no se presenta reconocimiento simulado.

## Transporte y privacidad

Esta primera versión usa un túnel USB `adb reverse tcp:8765 tcp:8765`.
El puente escucha exclusivamente en 127.0.0.1:8765 y Ollama en 127.0.0.1:11434.
No se abrieron puertos de Windows ni acceso desde internet. El prototipo aún
no funciona por Wi-Fi; la conexión LAN autenticada queda pendiente.

Cada petición al puente requiere una credencial aleatoria, guardada fuera de
OneDrive en `%LOCALAPPDATA%\BMO\private\connection.json`, y en el almacenamiento
privado de la app. No se incluye en el APK ni en los registros. No compartir
este archivo. La configuración de copia/transferencia de la app excluye sus datos.
No se guardan conversaciones en el servidor. El puente no contiene herramientas,
terminales ni rutas para ejecutar acciones del sistema.

## Hardware y entorno verificados

- HP Victus 16-d0xxx, Windows 11 Home Single Language x64.
- i5-11400H: 6 núcleos, 12 hilos; aproximadamente 24 GB de RAM.
- RTX 3050 Laptop GPU: 4096 MiB; controlador 610.91.
- S22 SM-S901E: Android 16, API 36, arm64-v8a.
- Python 3.14.7; Android Studio con Java 25.0.4.
- Gradle 9.3.1, AGP 9.1.1, compileSdk 37, targetSdk 36, build-tools 36.0.0.

Se eligieron Canvas y Java nativos para validar el prototipo con pocas dependencias.
Kotlin/Compose siguen siendo una opción para una interfaz más amplia. El puente
actual usa la biblioteca estándar de Python; FastAPI/WebSockets no eran necesarios
para este intercambio por turnos. Vosk pequeño español se usa para la activación;
el servicio local es-US de Android transcribe las preguntas. La voz de referencia
usa Chatterbox en GPU con un entorno Python 3.11 separado. Ver VOZ.md.

## Compilar e instalar

En PowerShell, desde la subcarpeta `android`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

Desde la raíz del proyecto:

```powershell
python iniciar_bmo.py --install
```

APK de desarrollo: `android/app/build/outputs/apk/debug/app-debug.apk`.
No es una versión estable ni está preparada para publicar en Play Store.
El script instala únicamente con `--install`; el lanzador normal no reinstala.

## Pruebas

```powershell
python -m unittest discover -s server -v
python benchmark_ollama.py bmo --output benchmark-bmo.json
```

Las pruebas de seguridad usan respuestas de modelo simuladas para aislar la lógica;
`qa-puente-real.json` registra una petición real al modelo. No equivalen a una
prueba completa de voz. Las mediciones anteriores de respuestas calientes de
Qwen2.5 fueron 0.23–0.60 s; la carga inicial puede añadir unos 44 s.
Ver `PROGRESS.md` para resultados y problemas observados.

## Fuentes técnicas

- https://developer.android.com/build/releases/agp-9-1-0-release-notes
- https://developer.android.com/reference/android/speech/SpeechRecognizer
- https://docs.ollama.com/api/chat
- https://ollama.com/library/qwen2.5:3b

Pendientes: Wi-Fi seguro, calibración de activación/consumo, memoria persistente, reconocimiento
facial, alarmas y control de Windows. No se anuncian como funciones disponibles.

## Elegir la voz

Mantén pulsada la cara y entra en **Cambiar voz**. Las primeras tres opciones
usan voces locales de Android: **Aguda y alegre**, **Suave y pausada** y **Natural**.
**Compañero curioso · laptop** usa la propuesta de voz propia aprobada el 29 de
noviembre. Usa Chatterbox latinoamericano con referencia sintética local de Android,
sin los videos del personaje ni cambios de pitch/velocidad. Expresividad .40,
CFG .40 y temperatura .60, iguales a la muestra elegida.
La selección se conserva y siempre se mantiene el trato de tú.
El perfil de referencia tiene ajuste suave y seseo aplicado únicamente al texto
de síntesis; el texto que se muestra conserva su ortografía normal.

La voz usa la RTX 3050 cuando está disponible; el modelo de conversación usa CPU
para reservar la memoria gráfica. La prueba completa de texto y síntesis tardó
9.45 s con un perfil anterior (sin dictado ni reproducción); no es una medida del
perfil actual. La muestra de voz propia fue aprobada como dirección para BMO;
no se presenta como réplica del personaje.
Mientras se genera audio aparece «Estoy preparando mi voz». Si falla, la app
avisa y usa la voz del teléfono. El saludo fijo se conserva para reproducirse
rápidamente; no se guardan audios de conversaciones en el servidor.

## Laboratorio RVC independiente

La auditoría actual está en AUDITORIA_VOZ.md y las instrucciones completas en
voice_lab/GUIA_DESDE_CERO.md. Abre Iniciar laboratorio RVC.cmd para importar .pth/.index
autorizados, convertir audio, comparar A/B, registrar valoraciones o entrenar con
muestras autorizadas. El motor ya está instalado aparte en LocalAppData/BMO/rvc-lab.
No se usan API de pago ni se aplica una voz nueva al teléfono. No se entrena con
los videos del personaje sin autorización confirmada para ese uso.

Se verificaron conversión CPU/GPU y una época técnica con TTS sintético, no una
voz de BMO. El usuario debe aprobar un resultado concreto antes de integrar.

## Reconexión USB automática

Al abrir Iniciar BMO.cmd se activa un pequeño proceso de reconexión en segundo
plano, dedicado al teléfono autorizado que se vinculó. Cada 3 s comprueba su
presencia y la redirección tcp:8765. Al volver a conectar el cable, restaura el
enlace si se perdió, sin abrir/reiniciar la app ni borrar la conversación.
No modifica otros teléfonos, puertos, permisos ni el perfil de voz.

Debe quedar la laptop encendida y BMO iniciado. Después de reiniciar Windows,
abre Iniciar BMO.cmd una vez para iniciar el puente y la reconexión. No se añadió
inicio automático de Windows. Si Android solicita autorizar depuración USB,
debes aceptarla en el teléfono. Estado privado: LocalAppData/BMO/private/usb-status.json.

## Responder directamente y contar historias

BMO debe responder o crear el texto solicitado, sin repetir la pregunta ni
encargarle la tarea al usuario. Solo pide aclaración si falta un dato esencial.
Las historias usan instrucciones narrativas con inicio/problema/desenlace; no
quedan sujetas al límite de una frase de conversación. No es garantía de que un
modelo pequeño acierte todos los hechos: las operaciones numéricas binarias
simples se resuelven aparte con cálculo acotado y sin ejecutar código.

La voz elegida se conserva. Para textos largos se reproducen fragmentos mientras
se prepara el siguiente, en lugar de esperar a todo el audio. Puede haber pausas
si la síntesis tarda más que la reproducción. La escucha de continuación empieza
solo al acabar toda la respuesta. Ollama y kernels de voz se preparan al iniciar;
Ollama conserva el modelo cargado 30 minutos. Las métricas chat_ms,
speech_prepare_ms y first_audio_ms del diagnóstico ayudan a distinguir demoras.

## Respuesta progresiva y extensión adaptativa

La voz de laptop usa /chat_stream: el primer fragmento llega mientras Ollama sigue
escribiendo y la síntesis se ejecuta en otro trabajador. No necesita terminar todo
el texto para preparar audio. Preguntas normales reciben una respuesta breve;
cuentos conservan el desenlace y las peticiones de detalle tienen más espacio.
Las otras voces Android siguen usando la ruta /chat compatible.

Saludos e identidad tienen respuestas directas. Solo se conservan en disco los
WAV de cuatro frases predefinidas (voice/phrases.py), nunca audios de conversación.
La primera generación de una frase nueva puede tardar; sus repeticiones ya usan
el audio preparado. La voz aprobada mantiene sus parámetros y referencia.

Mediciones puntuales en S22 después de recibir el texto: pregunta sencilla 5.1 s,
primer audio de cuento 8.9 s y saludo ya preparado 0.06 s. No incluyen el dictado,
no son máximos garantizados y varían con la petición/carga. Para diagnosticar se
registran first_text_ms y speech_started_before_text_done además de los tiempos
anteriores; no se guarda el contenido. La escucha sigue cerrada entre fragmentos.
La respuesta completa y el aviso de recorte se pueden consultar en opciones.

Protocolo empleado: https://docs.ollama.com/api/streaming
