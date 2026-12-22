# Expresiones y comportamiento local de BMO

Módulo añadido el 29 de noviembre de 2026. Conserva el dibujo base y la voz
«Compañero curioso · laptop». No instala modelos nuevos ni usa servicios de pago.

Actualización de fase 2.1: [ANIMACIONES.md](ANIMACIONES.md) describe el nuevo
director autónomo y el refinamiento visual. La detección real de música/portadas
de Windows y WASAPI sustituye las limitaciones de la primera versión descrita
más abajo; consulta [WINDOWS.md](WINDOWS.md). El tacto sigue siendo opcional.

## Cómo usarlo en el S22

- **Un toque:** despierta y abre la escucha, como antes.
- **Doble toque:** reacción juguetona, sin pedir una respuesta a Ollama.
- **Deslizar hacia abajo:** silencia la voz durante diez minutos. Puedes seguir
  preguntando y leer el resultado en «Leer última respuesta».
- **Deslizar hacia arriba:** restaura la voz de inmediato.
- **Mantener pulsado:** abre las opciones anteriores y las nuevas.

En **Comportamiento y pantalla** puedes elegir gestos espontáneos apagados,
tranquilos (45–63 segundos), normales (25–43) o juguetones (12–30). Estos intervalos
son oportunidades de hacer un gesto: se posponen mientras escucha, piensa,
habla, duerme o tiene un diálogo abierto. Los gestos espontáneos son silenciosos.

El modo bajo consumo reduce los fotogramas a unos seis por segundo; normalmente
usa unos quince en reposo y treinta mientras habla. Dormido, dos por segundo.
También existe una paleta oscura opcional para OLED. El rostro se desplaza unos
píxeles, parpadea, respira sutilmente y cambia la mirada. Tras unos 90 segundos sin
interacción, se atenúa y permite que Android apague la pantalla. Esto reduce
exposición y trabajo; no garantiza evitar desgaste OLED.

Android activa automáticamente el ahorro visual cuando informa ahorro de batería,
estado térmico moderado o superior, o batería a 40 °C o más. Se limita el brillo de
la ventana de BMO, sin cambiar el brillo global ni las opciones de otras apps.
La temperatura mostrada es **la batería**, no una medición de CPU o superficie.

## Rostro y expresiones

La geometría neutral conserva las coordenadas, proporciones, colores y primitivas
del dibujo previo: ojos en 33 % / 67 % del ancho, a 38 % de altura; boca centrada
a 64 %, ojos de 19 × 30 unidades y sonrisa cuadrática de 66 unidades a cada lado.
Las microanimaciones desplazan ese mismo rostro. Las expresiones modifican sus
ojos y boca; algunas añaden cejas mínimas o rubor, sin introducir otro personaje.
La intensidad y las transiciones se interpolan suavemente.

Las veinte expresiones son neutral, feliz, muy emocionado, triste, preocupado,
enojado, sorprendido, asustado, pensativo, confundido, aburrido, cansado, dormido,
riendo, cantando, avergonzado, sonrojado, concentrado, curioso y celebrando.
«Cantando» es una expresión visual; no añade un sintetizador de canto.

## Laboratorio independiente

Mantén pulsado y entra en **Laboratorio de expresiones**. Elige la expresión,
ajusta su intensidad y prueba sueño/despertar. La pantalla principal pausa su
micrófono y reproducción mientras usas el laboratorio. Al volver, recupera su
funcionamiento habitual; no se cambian la voz ni la conversación.

**Escuchar voz actual** reproduce una frase fija con el motor ya aprobado,
sin consultar Ollama. **Ritmo de WAV local** permite seleccionar un WAV PCM16
mono o estéreo, de hasta 8 MB. Solo se lee ese archivo y se crea una copia temporal
privada para reproducirlo; no se modifica el original. El movimiento sigue la
energía de ese audio. No es análisis de tempo, separación musical ni acceso al
audio de Spotify, YouTube o una película externa. El laboratorio permite el
apagado normal de pantalla de Android y detiene audio y animaciones al salir.

La boca usa RMS del WAV real en ventanas de 20 ms y la posición de reproducción
de MediaPlayer. Sigue volumen y silencios, **no fonemas ni formas de labios por
letra**. No altera el audio. Si se usa una voz nativa de Android sin PCM disponible,
la boca queda sin sincronía de amplitud; no se inventa una oscilación.

## Qué puede detectar de verdad

| Señal | Reacción y límite |
|---|---|
| Conversación, escucha y voz propias | Mirada atenta, pensamiento, emoción y boca sincronizada con el WAV propio. |
| Toque, doble toque, inactividad y hora | Juego, despertar, descanso, aburrimiento y cansancio nocturno. |
| Aplicación en primer plano en Windows | Detecta programación en ejecutables conocidos; juegos de una lista conservadora. No ve contenido, resultados, puntuación ni errores de código. |
| Spotify u otro reproductor abierto | Solo indica aplicación musical abierta; no afirma que esté reproduciendo. |
| VLC/MPV y reproductores conocidos | Indica multimedia, sin inferir si es película o canción. |
| Reproducción que Android señala como música | Cambia ambiente y expresión. No dispone del audio ni de sus pulsos. |
| Actividad elegida por ti | Puedes declarar «estoy jugando», «escuchando música», «viendo una película», «programando» o «conversando». Se identifica como declarada, no detectada. |
| Recordatorio local vencido | Reacción curiosa y aviso con el texto que guardaste. |
| Conexión fallida o batería caliente observadas | Preocupación y/o reducción visual. Las llamadas conservan su pausa de voz y micrófono. |

**Actividad y estados internos** muestra la actividad, su procedencia y los seis
estados **simulados**, acotados entre 0 y 100: energía, ánimo, curiosidad, atención,
entusiasmo y sociabilidad. Se ajustan gradualmente por descanso, noche,
interacciones, emociones y actividades observadas. Son reglas locales, no
sentimientos reales ni lectura de tu estado de ánimo.

La consulta de actividad se realiza cada ocho segundos solo con BMO abierto.
El puente consulta el ejecutable en primer plano mediante Windows, sin capturas,
títulos de ventanas, contenido, historial ni ejecución de órdenes. Una señal
antigua se descarta tras veinte segundos. Navegadores y procesos desconocidos
devuelven «sin actividad identificada». No se solicitan permisos de cámara ni
lectura de notificaciones.

## Recordatorios locales

En **Recordatorios locales** puedes guardar un texto de hasta 160 caracteres para
dentro de 1–180 minutos. Hay un recordatorio pendiente a la vez; guardar otro lo
sustituye. Se conserva en las preferencias privadas y puedes verlo o eliminarlo.
Se avisa con BMO abierto, cuando termina de atender una interacción. Si la app
estaba cerrada, el aviso se entrega al volver. Es un aviso visual silencioso; no
una alarma del sistema ni una notificación garantizada en segundo plano.

## Emoción desde Ollama y transmisión de voz

Una respuesta del modelo usa este contrato:

```json
{"text":"Me alegra que lo hayas conseguido.","emotion":"happy","intensity":0.7,"animation":"nod"}
```

Se utiliza `format: "json"` de la API local y validación propia. El texto se
extrae incrementalmente del campo `text`; al cerrarse ese campo puede empezar a
preparar la voz aunque falten los metadatos. Los campos de emoción y animación
no se envían al TTS. Los metadatos válidos se aplican al recibir la respuesta;
una emoción, intensidad o animación desconocida vuelve a neutral. Las respuestas
antiguas de texto plano también usan neutral. Los escapes Unicode se decodifican
y se rechazan claves duplicadas y controles inválidos.

El modelo pequeño produjo narraciones demasiado telegráficas al forzar toda la
salida con una gramática de JSON Schema. Se eligió modo JSON, ejemplos y
validación local para conservar texto natural. No hay una segunda petición para
escoger una emoción ni consultas a Ollama por fotograma o por gesto espontáneo.
La elección emocional puede ser imperfecta; el laboratorio permite ver todas las
expresiones aunque el modelo no las elija habitualmente.

La transmisión por fragmentos, caché de frases fijas, conversación de seguimiento,
activación «Hola BMO», voz elegida, pausa en llamadas, servidor autenticado y
reconexión USB permanecen en su recorrido existente. La voz y el laboratorio RVC
no se modificaron. Los metadatos añaden algunos tokens: no se promete una latencia
idéntica para todas las preguntas.

Referencia de API: [salida estructurada de Ollama](https://ollama.com/blog/structured-outputs)
y [API oficial](https://github.com/ollama/ollama/blob/main/docs/api.md).

## Verificación reproducible

- Python: `python -m unittest discover -s server -p 'test_*.py'`.
- Android: `assembleDebug assembleDebugAndroidTest lintDebug` con JDK de Android Studio.
- Prueba Java independiente: `android/qa/BehaviorCheck.java`, junto con
  `Expression.java`, `BehaviorEngine.java` y `AudioEnvelope.java`.
- Instrumentación `VoiceSmokeInstrumentation`, casos `expressions`, `greeting`,
  `short`, `story` y `cancel`, en el S22 real.
- `qa/expressions-contact.png`: Canvas real de las veinte expresiones.
- `qa/face-neutral-comparison.png`: dibujo previo junto al neutral actual.
- Los resultados de integración y tiempos de esta ampliación se guardan en
  `qa/expressions-phone-results.json`; son ensayos puntuales con peticiones
  sintéticas, no máximos garantizados ni mediciones del dictado.

Verificación realizada: 37 pruebas Python y la prueba Java de estados/PCM
correctas; compilación y lint Android sin errores (16 avisos, principalmente
versiones, orientación, ABI y textos solo en español). En el S22 pasaron los cinco
casos de integración, incluida cancelación sin WAV pendientes y aislamiento del
laboratorio. La comparación visual del Canvas conserva el rostro neutral previo.

En estos ensayos, desde texto reconocido hasta el primer sonido: saludo fijo
79 ms, pregunta breve 6,037 s y cuento 9,739 s. El cuento produjo cuatro frases,
emoción feliz y cuatro fragmentos de voz completos. El teléfono tenía activo el
ahorro visual automático (unos seis fotogramas/s), batería a unos 30–31 °C y
estado térmico de Android 0. Son observaciones de esos ensayos, no de una sesión
larga ni una garantía térmica o de latencia. La respuesta breve y el cuento
añadieron aproximadamente un segundo respecto a los ensayos anteriores. La
salida estructurada añade tokens; también cambian el texto generado y la carga,
por lo que esta no es una comparación controlada. La síntesis continúa en
paralelo con el texto.
