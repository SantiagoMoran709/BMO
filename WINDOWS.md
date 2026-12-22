# Actividades reales de Windows

El S22 muestra el rostro original a la izquierda y contenido contextual a la
derecha, en horizontal y pantalla completa. El desplazamiento es suave y uniforme;
no cambia las proporciones de las primitivas del rostro ni la voz aprobada.
Al desaparecer la actividad, el rostro vuelve al centro y al verde original.

## Datos y funcionamiento

El observador local `activity/windows_observer.py` usa las sesiones multimedia
de Windows (GSMTC), sus eventos y una comprobación periódica. Recibe título,
artista, álbum, estado, posición, duración y miniatura cuando la aplicación los
publica. Spotify sigue detectable minimizado. Pausar conserva la portada y muestra
el estado de pausa; cerrar o detener la sesión elimina su actividad.

La imagen se normaliza en memoria, se transmite por el puente autenticado y se
usa para obtener la ambientación. Si Windows no ofrece miniatura se muestra un
símbolo representativo: no se busca una portada por coincidencias dudosas ni se
usa una imagen de demostración. Se observó este caso en una canción real de
Spotify. Una imagen que sí entrega el proveedor debe cargarse correctamente.

WASAPI captura la mezcla de salida de Windows cuando hay música y un teléfono
suscrito. Calcula amplitud, bandas y cambios de energía; no graba audio en disco.
Es la mezcla del sistema, no una pista aislada de Spotify: otros sonidos pueden
influir. El teléfono suprime el movimiento musical mientras escucha, piensa o
habla; la boca continúa usando el audio real de su propia voz.

Las sesiones de Chrome/Edge pueden etiquetar incluso videos y anuncios como
música. Sin información adicional se muestran como contenido multimedia neutro.
La extensión opcional de `activity/browser_extension/` obtiene metadatos del
contenido real de YouTube, YouTube Music y Spotify web. Está preparada pero **no
instalada**; instrucciones y permisos en su `LEEME.md`. La extensión actual
enriquece una sesión del navegador que Windows ya detecta.

Los juegos se detectan por procesos conocidos, incluso fuera de primer plano.
Blasphemous tiene configurada su portada oficial de Steam. El tiempo indicado
es tiempo abierto, no tiempo efectivo jugando. No se deducen muertes, victorias,
puntuaciones ni imágenes de una partida. Su prueba real está pendiente de abrir
el juego o localizar su ejecutable.

La voz y la conversación siguen disponibles con el panel visible. Las reacciones
a música, anuncios, videos y juegos son visuales y silenciosas; se retiró el
generador de comentarios espontáneos. La música no anima la boca como canto.
El diagnóstico de Windows está en el menú que
se abre manteniendo pulsado el rostro, sin barras permanentes.

## Conexión y recuperación

El transporte instalado sigue siendo USB, con `adb reverse` y el servidor limitado
a `127.0.0.1`. Wi-Fi/LAN no está implementado. ADB es el puente de comunicación
entre la laptop y Android; no es necesario manejarlo durante el uso normal.

`server/usb_guardian.py` comprueba el enlace cada tres segundos, restaura el puerto
de BMO y arranca ADB cuando falta. El arranque del puente tiene un plazo propio
de 25 segundos: no se interrumpe con el límite más corto de una consulta al
teléfono. Se utiliza el backend USB nativo para estos procesos, sin cambiar
variables globales de Windows. La recuperación no reinicia la app ni toca otros
puertos. Para un teléfono físicamente presente pero inaccesible se aplica una
recuperación limitada que respeta otros dispositivos y autorizaciones pendientes.

Si falta conexión, BMO muestra «Sin conexión con la laptop · reintentando
automáticamente». Reconectar no resuelve por sí solo permisos revocados, un cable
defectuoso o una laptop apagada. Ninguna prueba garantiza ausencia de todos los
fallos de Windows o de hardware.

## Evidencia y pruebas pendientes

- `qa/usb-recovery-real.json`: S22 real, pérdida del puerto recuperada en 3059 ms
  y parada completa de ADB recuperada en 8532 ms; mismo proceso de BMO en ambos
  casos. Son observaciones puntuales, no tiempos máximos garantizados.
- `qa/windows-voice-acceptance.txt`: prueba en S22 con contenido real, horizontal,
  pantalla completa y conversación con panel visible; respuesta de voz completa,
  24 muestras de boca y portada cargada. Primer audio: 10999 ms en ese ensayo.
- `qa/windows-content-phone.png`, `qa/windows-after-voice-phone.png` y
  `qa/windows-phone-live-after-usb-repair.png`: capturas de la app con contenido
  real, sin datos de demostración.
- `qa/windows-spotify-minimized.json`: detección de Spotify minimizado en Windows;
  no demuestra por sí sola la presentación simultánea en el teléfono.
- `qa/windows-first-real.json`: muestra del observador, aproximadamente 0.6 % de
  CPU y 62.8 MB de RAM. No incluye Ollama ni la síntesis de voz; el observador no
  usa GPU. No es un estudio prolongado de consumo.
- Pasaron 45 pruebas Python del servidor, dos pruebas de señales/normalización
  y compilación de APK principal, instrumentación y lint sin errores. Las pruebas
  unitarias no sustituyen las comprobaciones con música o juegos reales.

Siguen pendientes la matriz completa de pausa/reanudación/cambio/cierre y retorno
al centro, YouTube y YouTube Music con la extensión, juego real y juego con música,
y mediciones prolongadas. No se han aprobado los quince escenarios completos.

El entorno de actividad está aislado en `%LOCALAPPDATA%\BMO\activity-env` y sus
dependencias están fijadas en `activity/requirements.txt`. No se modificó el
entorno de la voz para instalarlo. No se utiliza ninguna API de pago.
