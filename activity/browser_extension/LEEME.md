# Complemento opcional para Chrome y Edge

Windows entrega portadas y metadatos de muchas sesiones sin ninguna extensión.
Sin embargo, Chrome identifica como música incluso algunos videos/anuncios y
su sesión puede llamarse solamente «Chrome». Este complemento aporta el nombre
del sitio, tipo de contenido y portada disponible en su reproductor.

Solo se ejecuta en YouTube, YouTube Music y Spotify Web. Lee el título, artista,
imagen y estado de reproducción de esos sitios. No lee cookies, contraseñas,
historial, otros dominios ni el contenido de tus conversaciones. No controla la
reproducción y no contacta ningún servidor externo. Un host nativo local envía
metadatos al puente BMO autenticado; la extensión nunca recibe su token.
El observador solo complementa una sesión real de Chrome/Edge cuyo título coincida.

La instalación requiere que apruebes y cargues esta extensión local. No se
modificaron las opciones de seguridad del navegador ni se instaló automáticamente.

1. En Chrome abre `chrome://extensions` (Edge: `edge://extensions`).
2. Activa el modo de desarrollador y elige «Cargar descomprimida».
3. Selecciona `activity/browser_extension`.
4. Copia el ID de la extensión que muestra el navegador.
5. En la carpeta BMO ejecuta:

```powershell
python activity/register_browser_host.py --extension-id ID_QUE_COPIASTE
```

El registro se limita a tu usuario de Windows y a ese ID. Después recarga la
pestaña de YouTube/YouTube Music/Spotify Web y reproduce contenido. No hace falta
iniciar sesión ni introducir credenciales para el puente; el sitio conserva su
sesión normal. El complemento distingue YouTube Music por su dominio y música en
YouTube cuando el propio sitio publica la categoría Music; no adivina por el título.

Para retirarlo, elimina la extensión desde el navegador. El host no arranca solo:
sin la extensión no hay lectura del sitio. Las claves de registro son
`HKCU\Software\Google\Chrome\NativeMessagingHosts\local.bmo.media` y su equivalente
`Microsoft\Edge`; los archivos del host están en `%LOCALAPPDATA%\BMO\private\browser-host`.
