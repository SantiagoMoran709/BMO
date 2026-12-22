# Instalación de BMO desde cero (Windows + Android)

Este repositorio contiene el prototipo y su documentación. No requiere un servicio de IA de pago. La implementación actual usa USB, Windows y Android; no se ha validado el puente en macOS.

## 1. Requisitos
- Git, Python 3, Ollama y Android Studio con SDK Platform Tools (ADB).
- SDK Android 37, Build Tools 36.0.0 y JDK incluido en Android Studio. Consulta README.md para las versiones probadas.
- Teléfono Android 12 o posterior arm64, cable USB de datos. Habilita opciones de desarrollador y depuración USB, acepta únicamente tu PC.
- La síntesis Chatterbox usa un entorno Python 3.11 independiente; consulta VOZ.md y voice_lab/GUIA_DESDE_CERO.md para voz y laboratorio opcionales.

## 2. Modelo de conversación local

Abre PowerShell en la raíz del proyecto, con Ollama activo:

```powershell
ollama pull qwen2.5:3b
ollama create bmo -f Modelfile.bmo
ollama list
```

Verifica que aparezca bmo. No expongas Ollama ni el puente a Internet.

## 3. Reconocimiento de activación local
Descarga el modelo español pequeño **vosk-model-small-es-0.42** desde https://alphacephei.com/vosk/models y descomprime su contenido en `android/app/src/main/assets/vosk-es/` (deben existir directamente las carpetas am, conf, graph e ivector). El modelo no se versiona para evitar duplicar binarios de terceros.

## 4. Compilación Android
Desde la carpeta android, como en README.md:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

Conecta el teléfono por USB. Asegúrate de que ADB detecte un único dispositivo autorizado. Desde la raíz:

```powershell
python iniciar_bmo.py --install
```

Después puedes iniciar mediante Iniciar BMO.cmd. El script genera una credencial aleatoria local en %LOCALAPPDATA%/BMO/private/connection.json y la transmite al almacenamiento privado de la app; no es necesario copiar el token anterior.

## 5. Voz y funciones opcionales
Sigue VOZ.md para reproducir el entorno y modelos de síntesis. Para conservar exactamente una voz personalizada, restaura tus recursos de voz privados en %LOCALAPPDATA%/BMO/private/voice (no publiques esos audios ni referencias). Las dependencias descargables no están incluidas. Utiliza los perfiles de Android si no has reinstalado la síntesis de laptop.
Consulta WINDOWS.md, INTERFAZ.md, EXPRESIONES.md y ANIMACIONES.md para las funciones implementadas. Para el complemento opcional de navegador consulta activity/browser_extension/LEEME.md.

## 6. Pruebas y límites
```powershell
python -m unittest discover -s server -v
```

La instalación y las pruebas de este respaldo no se ejecutaron en una nueva computadora. Los registros históricos, capturas, videos de referencia, audios privados, archivos de configuración local con credenciales, modelos descargables y compilados se mantienen fuera del repositorio público. Los documentos de progreso pueden hacer referencia a evidencias que solo están en el respaldo privado. No se garantiza compatibilidad con Android o SDK distintos de los documentados.
