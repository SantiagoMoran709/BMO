# Fase 2.1: presencia y animación autónoma

La ampliación usa el mismo rostro Canvas y la voz «Compañero curioso · laptop».
No añade minijuegos, controles, gestos táctiles, modelos ni servicios de pago.
Los accesos táctiles que ya existían siguen disponibles; las secuencias nuevas
no necesitan ninguno de ellos. BMO sigue horizontal y a pantalla completa.

Corrección solicitada: no comenta espontáneamente las canciones, anuncios o
actividades y no mueve la boca como si cantara. La música conserva caritas,
sonrisas, miradas y movimiento del rostro. Las respuestas a la persona mantienen
la voz aprobada y su sincronización labial real. Se retiraron el generador de
comentarios y sus opciones anteriores, incluidas las preferencias guardadas.

## Qué hace por sí mismo

Alterna quietud con miradas hacia los cuatro lados, exploración moderada de la
pantalla, inclinaciones, acercamientos, relajación, sonrisa progresiva, risa
silenciosa, curiosidad, confusión y entusiasmo con pequeños saltos. Una energía
simulada baja favorece bostezo y somnolencia. Se mantienen sueño, despertar y
las veinte expresiones originales, incluidas sorpresa, preocupación y celebración.
Las reacciones no implican sonidos nuevos ni cambian el audio de la voz.

Cuando recibe una actividad real, observa su portada, se inclina y se acerca
ligeramente. Una nueva canción inicia otra reacción breve; los paquetes de
actualización de esa misma canción no repiten la secuencia. Al desaparecer el
contenido mira al lugar que ocupaba y vuelve al centro. El área de movimiento
es menor cuando comparte pantalla para evitar invadir el panel contextual.

La música usa únicamente energía, bandas y transitorios medidos por WASAPI en
la laptop. Las señales suaves producen movimientos pequeños; una energía mayor
permite más entusiasmo y saltos. Al pausar, quedarse en silencio o caducar la
señal se detiene el baile. Respiración y pequeños desplazamientos de protección
OLED son animaciones de reposo independientes, no sincronización musical falsa.
Se conserva la limitación del capturador: recibe la mezcla de salida de Windows,
no una pista aislada de cada aplicación.

El panel mantiene imágenes reales o un respaldo explícito si faltan. Ahora usa
esquinas redondeadas, sombras geométricas discretas, degradado derivado de la
portada, título de hasta dos líneas, artista y plataforma con jerarquía distinta,
progreso mínimo y un visualizador de las tres bandas recibidas. En los cambios
se desvanece cada portada junto a sus textos. No se agregaron botones de reproducción.

## Prioridades y arquitectura

`AnimationEngine.java` es Java independiente de Android, de la red y del tacto.
Recibe reloj, estados simulados, fase conversacional, actividad y audio validado.
Produce canales de posición, escala, rotación, mirada, parpadeo, expresión e
intensidad. Puede reutilizarse con otro renderizador o dispositivo de entrada.

La prioridad es sueño/conversación, expresión explícita validada, acontecimiento
contextual y secuencia espontánea. Escuchar mantiene atención, pensar desvía
ligeramente la mirada y hablar conserva la expresión del modelo con movimientos
moderados. La boca sigue siendo un canal independiente ligado al PCM y la
posición real de reproducción. La conversación, incluido su plazo de continuación,
suprime el baile y las secuencias autónomas. Una reacción pendiente solo se
retoma si sigue vigente; no se acumulan gestos antiguos.

`BmoFace.java` conserva las primitivas de ojos y boca y aplica transformaciones
uniformes. Interpola la expresión y usa un único reloj de dibujo, incluso si el
observador envía diez muestras de audio por segundo. `ContextRenderer.java`
presenta el contenido real y conserva como máximo dos imágenes durante el cambio.
`BehaviorEngine.java` conserva los seis estados simulados. Los metadatos de Ollama
siguen validados por el recorrido existente, sin consultas adicionales por gesto.

La frecuencia se conserva en «Comportamiento y pantalla». Apagar secuencias
espontáneas no elimina el parpadeo, el reposo mínimo o las reacciones a eventos
reales. Los intervalos incluyen tranquilidad después de cada secuencia; no hay
movimiento continuo. El ahorro visual existente reduce frecuencia y amplitud,
mantiene brillo limitado y pausa los fotogramas al salir. No se desactiva el ahorro
del teléfono para lograr más fluidez.

## Validación en el S22

- `qa/phase21-idle-real.txt`: veinte segundos sin actividad multimedia, sin
  inyección de audio, expresiones ni toques; se observó una secuencia autónoma.
- `qa/phase21-cycle-real.txt`: Spotify real, cambio de «End of Beginning» a
  «Read My Mind», pausa que detuvo el baile, reanudación y cierre con regreso al
  centro. Capturas `phase21-paused.png` y `phase21-recentered.png`.
- `qa/phase21-autonomy-real.txt`: primera observación de 75 segundos con «Kids»,
  portada real, mirada hacia ella, exploración automática, períodos de calma y
  prioridad conversacional comprobada mientras sonaba el PCM real de la voz.
  Esta prueba motivó limitar el renderizado a un reloj único en bajo consumo.
- `qa/phase21-autonomy-final.txt`: repetición con el limitador de renderizado;
  correcta: 456 fotogramas con música en 75 segundos, observación de portada,
  confusión espontánea y calma. Prioridad conversacional con PCM real correcta;
  primer audio a los 4.688 s en esa consulta sintética. Ese tiempo no se atribuye
  a las animaciones ni es un máximo garantizado.
- `qa/phase21-expressions-regression.txt`: veinte expresiones, respaldo neutral
  ante metadatos inválidos, silencio/restauración, límites de fotogramas, audio PCM
  del laboratorio e independencia de la pantalla principal: correctos.
- `qa/phase21-face-neutral-comparison.png`: comparación del Canvas neutral con
  el dibujo previo; se conservan las formas y proporciones.
- `android/qa/AnimationCheck.java`: prueba temporal de variedad, calma, doble
  parpadeo, prioridades, expiración, sueño/despertar, audio ausente y límites de
  transformación. Las señales sintéticas de esta prueba son solo unitarias.
  `BehaviorCheck.java` conserva la prueba de estados y PCM.
- `qa/phase21-build.log`: APK principal, instrumentación y lint compilados;
  lint informa cero errores y 22 avisos, principalmente configuración y textos.

Muestra final de 22 segundos con la app normal, fuera de instrumentación:
132 fotogramas, coherente con el modo automático de ahorro de unos seis/s.
Tiempo p50 17 ms, p95 20 ms y GPU p95 9 ms. Android informa 90 fotogramas fuera
de su plazo (68.18 %) y cuatro según su contador legacy (3.03 %): se conservan
ambos datos en `qa/phase21-gfx-final.txt`, sin presentar el ensayo como validación
de fluidez a 60/120 Hz. PSS de la app 215553 KB, incluido el activador Vosk y
las superficies; no es memoria atribuible solo a las animaciones. Observador
Windows: muestra de 0.9 % CPU, 64 MB RAM y sin GPU. La voz sí usa la GPU de la
laptop, como antes. Batería del teléfono 31.9 °C y estado térmico Android 0 en
esa muestra; no demuestran ausencia de calor en sesiones prolongadas.

La consulta sintética de voz se usa para probar reproducción y prioridades,
no exactitud del modelo: en los dos ensayos respondió erróneamente «seis» a los
días de una semana. Queda registrado como incidencia de generación de texto;
esta fase no cambió el modelo ni el servidor de conversación.

No se considera demostración de detección real de juegos una secuencia unitaria
con `kind=game`. La comprobación con Blasphemous sigue pendiente de disponer del
juego abierto o su ejecutable; tampoco se instaló la extensión opcional de
navegador ni se afirma validación completa de YouTube Music. No se avanzó a una
fase posterior ni se implementó hardware adicional. Los resultados son ensayos
puntuales, no mediciones prolongadas de batería, desgaste OLED o consumo jugando.
