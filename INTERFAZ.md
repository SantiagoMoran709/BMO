# Reloj, paneles y menú de BMO

## Refinamiento con las referencias del usuario

El menú muestra seis accesos en una cuadrícula: Automático, **Música**,
Concentración, Monitoreo, Reloj y Programación. «Modo música», «muestra la música»
y «vuelve a la música» permiten regresar directamente por voz. «Modo
concentración» equivale a estudio. Cambiar de panel conserva el temporizador que
esté en marcha. Música usa la sesión multimedia real incluso si otra actividad,
como un videojuego, es el contexto principal de Windows. Sin sesión detectada
muestra espera, sin presentar una portada antigua como reproducción actual.

Música combina una ficha de portada con cristal translúcido y un abanico de hasta
cuatro reproducciones recientes. Las fichas laterales se van llenando con títulos
e imágenes recibidos realmente; no representan una cola futura ni canciones de
demostración. El historial es solo de la instancia de la app y permanece en RAM.
Toda la pantalla comparte un degradado de la paleta real de la portada: se retiró
la división entre un lado claro y otro oscuro. Las formas de ojos y boca se
conservan. La boca no canta y no hay comentarios espontáneos.

El baile tiene mayor amplitud de desplazamiento, inclinación y saltos. Los pasos
alternados nacen de transitorios observados del audio y su intensidad depende de
la energía medida; no hay un tempo aleatorio. Sin calor, usa aproximadamente
12 fotogramas/s en ahorro y 24 normalmente durante música; reposo conserva sus
límites anteriores. Con estado térmico moderado o batería a 40 °C conserva el
límite de unos seis/s. La conversación sigue teniendo prioridad.

En Concentración la fotografía proporcionada (`descarga.jpg`) es el fondo completo.
El original se copió sin alterar a `assets/focus_scene.jpg`; el encuadre inferior
conserva a los personajes y el cruce al adaptarlo al S22 horizontal. No hay una
placa azul, verde u otro rectángulo detrás de BMO. La cara es más pequeña y ocupa
la esquina superior izquierda, con trazos claros de contraste, sus proporciones,
parpadeos, mirada y expresiones autónomas. El temporizador grande y la información
se dibujan sobre el mismo entorno. La voz personalizada no se modificó.

Monitoreo amplía la zona de lectura y los porcentajes principales de 29 a 52
unidades de dibujo, con gráficas mayores y datos secundarios más grandes.
Conserva exclusivamente las mediciones reales y las indicaciones de ausencia.

Validación en S22: `qa/reference-ui-integrated-final.txt` y
`qa/reference-ui-delivery.txt`, fondo fotográfico cargado, ida desde concentración
a Música y acceso Música visible en el menú. Se preservó una sesión de estudio
personal activa: no fue reemplazada por una sesión de prueba. En una observación
de 14 s con canción real hubo 164 fotogramas musicales y desplazamientos medidos
en ambos ejes, con un rango de inclinación de 6.84 grados. Son muestras puntuales,
no una medición prolongada de batería o rendimiento jugando. El render y los
límites del director también pasaron la prueba Java de prioridades y geometría.
Las veinte expresiones, silencio/restauración y laboratorio PCM se comprobaron
en `qa/reference-ui-expressions-final.txt`. Capturas `reference-final-study.png`,
`reference-final-music.png`, `reference-final-monitor.png` y `reference-final-menu.png`.

La ampliación conserva el Canvas del rostro, sus veinte expresiones, la voz
aprobada, la conversación, el enlace USB y las reacciones silenciosas. El reloj
se inspira en la fotografía: siete segmentos blancos biselados, ligera inclinación,
fondo oscuro y separador de animación suave. No usa una fuente descargada ni una
imagen con una hora fija. `ClockModel` obtiene la hora del dispositivo y aplica
`America/Guatemala`: formato HH:mm de 24 horas, día en español y fecha completa.
No hace ninguna petición a internet. Una hora incorrecta del dispositivo seguirá
produciendo una hora incorrecta; no se simula sincronización externa.

## Uso

Mantén pulsado el rostro, como antes, para abrir el menú temporal. Los modos
aparecen en la columna «Tu espacio» y la conversación y preferencias en la otra.
El resto de herramientas está en «Herramientas y estado». Las expresiones de
laboratorio siguen disponibles como herramienta opcional; no necesitas elegirlas
para que BMO se mueva.

En automático se muestra estudio si hay un temporizador activo, contenido real
multimedia/juego cuando existe, programación si el editor está en primer plano,
y el reloj si no hay otra actividad. Una sesión multimedia pausada conserva su
portada y estado, como antes. También puedes fijar reloj, monitor, programación
o estudio. La elección se guarda en el teléfono. Los cambios desvanecen el panel;
el rostro y su motor de animación permanecen activos.

También hay órdenes locales, después de «Hola BMO», sin pedirlas a Ollama:

- «Modo reloj», «muestra el reloj» o «pon el reloj».
- «Modo monitoreo», «muestra el monitor» o «muestra el monitoreo».
- «Modo programación», «modo estudio» o «modo automático».
- «Iniciar estudio», «empezar estudio» o «estudiar Sistemas operativos».
- «Pausar estudio», «continuar estudio» y «terminar estudio».

La confirmación hablada corresponde a esa orden explícita. No hay comentarios
espontáneos durante música, anuncios, cambios de modo o fases del temporizador.
La música no anima la boca como canto; sí conserva caritas, mirada y movimiento.

## Monitor y programación: fuentes y límites

`activity/telemetry.py` lee CPU, memoria, batería de la laptop y espacio libre de
la unidad del sistema mediante psutil, aproximadamente cada tres segundos con
un teléfono suscrito. Consulta la GPU NVIDIA mediante el `nvidia-smi` ya instalado
cada quince segundos, con plazo acotado. No muestra uso de la GPU Intel como si
fuera de NVIDIA. Guarda cuarenta muestras de gráficos solo en RAM, sin archivos
de telemetría en el uso normal. El modo sin teléfono pausa las nuevas mediciones.

Los paneles muestran ausencia de datos o conexión cuando corresponde. En esta
Victus se obtiene temperatura de GPU, pero esta integración no expone temperatura
de CPU: se indica «Temperatura no disponible». No equivale a afirmar que el
procesador carezca de sensor. No se instalaron controladores ni sensores nuevos.
Los avisos de carga alta usan el dato observado, y las reacciones importantes
se limitan en frecuencia. Los umbrales visuales son reglas de interfaz, no límites
de seguridad certificados del hardware: GPU a 85 °C, batería inferior a 15 % sin
corriente o unidad ocupada por encima de 95 %.

Programación usa el ejecutable y, únicamente para editores conocidos, el título
de su ventana en primer plano. Deduce proyecto y lenguaje cuando el editor los
publica; si no puede, muestra «Proyecto no identificado» / «Sin archivo
identificado». No lee el contenido de archivos ni calcula productividad. El tiempo
es el de esa sesión de editor en primer plano, no tiempo efectivo escribiendo.

Los datos llegan por el canal USB autenticado existente. Se mantienen sus límites:
sin transporte Wi-Fi/LAN y sin instalar la extensión opcional de YouTube/YouTube
Music. La nueva presentación musical utiliza los metadatos y portadas reales que
la integración ya recibe; no subsana con datos inventados la información que un
navegador no publique.

## Estudio

El menú permite elegir tema, concentración de 1–180 minutos y descanso de 1–60;
los valores iniciales son 25 y 5. El temporizador usa tiempo monotónico mientras
la app está abierta, para que cambiar la hora civil no cambie la sesión activa.
Guarda el plazo para restaurarse al volver. Completar la concentración inicia el
descanso, con una reacción visual silenciosa. El registro privado conserva hasta
treinta sesiones completadas; cancelar no crea una sesión completada.

El temporizador y el progreso representan tiempo restante, no una medición de la atención de la
persona. El modo estudio selecciona movimientos tranquilos y suprime el baile
aunque haya música. No implementa alarmas garantizadas con la app cerrada ni un
servicio Android en segundo plano: al reabrir se reconcilia el plazo guardado.

## Comportamiento y consumo

Se añadieron exploración con barrido de mirada, acercamiento curioso, estiramiento
suave, sonrisa discreta, doble reacción, saltos cortos, reflexión y asentamiento.
El director los selecciona por actividad, energía y estado simulado, con azar
acotado y pausas. El valor inicial de frecuencia es «normal» cuando no había una
preferencia guardada; respeta una frecuencia elegida previamente. Programación y
estudio usan una selección más tranquila. El reloj y los indicadores pueden atraer
la mirada, sin pedir una respuesta a Ollama ni reiniciar el rostro.

Los paneles comparten paleta oscura, tipografía y acentos discretos. Sus componentes
estáticos se desplazan unos pocos píxeles periódicamente. Entre 22:00 y 07:00 de
Guatemala baja el brillo de la ventana y la iluminación del reloj. Se conserva
el ahorro térmico y de batería, la pausa de dibujo al salir y el descanso tras
inactividad. No se promete ausencia de desgaste OLED ni un consumo fijo.

## Evidencia

- `qa/dashboard-phone-final.txt`: reloj y fecha reales de Guatemala, cuatro paneles,
  animación activa durante los cambios y un temporizador real que descendió
  aproximadamente 2100 ms. La sesión de comprobación no se guardó como estudio
  personal. Capturas `dashboard-clock.png`, `dashboard-monitor.png`,
  `dashboard-programming.png`, `dashboard-study-running.png` y `dashboard-menu.png`.
- `qa/dashboard-actual-sensors.json`: muestra real de la Victus, incluida GPU,
  memoria, batería y almacenamiento. No son valores fijos usados por la app.
- `qa/dashboard-expressions-test.txt`: las veinte expresiones, validación de
  metadatos, silencio/restauración y aislamiento/audio del laboratorio correctos.
- `qa/dashboard-autonomy-test.txt`: ensayo con Spotify en pausa; se observaron
  dos secuencias autónomas y ninguna muestra musical. No pasó el requisito de
  audio real porque no estaba reproduciendo; no se presenta como prueba musical.
- `qa/dashboard-autonomy-playing.txt`: la primera repetición encontró Estudio
  seleccionado, por lo que suprimió el baile. Se corrigió la precondición de la
  prueba y la restauración sincronizada de la preferencia antes de terminar la
  instrumentación; no se presenta ese ensayo como aprobado.
- `qa/dashboard-autonomy-final.txt`: repetición correcta en Automático, 75 s con
  música real, una secuencia de entusiasmo autónoma, tres reacciones contextuales,
  448 fotogramas con señal musical, portada real y calma. Prioridad conversacional
  comprobada con PCM real y 14 muestras de boca. La pregunta sintética fue
  «15 más 27», respondida 42; primer sonido en 4.774 s, sin promesa de latencia.
- `ToolsCheck.java`: zona horaria, día, fecha, medianoche y horario nocturno;
  pausa, continuación, restauración, reloj monotónico y conteo único de estudio.
- `AnimationCheck.java`: una hora de reloj simulado solo para pruebas unitarias,
  variedad, pausas, prioridades, sueño/despertar y límites geométricos.
- Tres pruebas de interpretación conservadora de títulos de editores y 45
  pruebas del servidor correctas. APK principal, instrumentación y lint compilados;
  cero errores y 26 avisos. Resumen en `qa/dashboard-report.json`. APK de test
  retirado y BMO restaurado en Automático, con la voz lista y activación habilitada.

Las pruebas no equivalen a medir batería durante horas, desempeño jugando o
funcionamiento con todos los editores. El proyecto/lenguaje de una sesión real
con archivos abiertos y la integración opcional de navegador conservan sus
límites descritos. No se utiliza ninguna API de pago.
