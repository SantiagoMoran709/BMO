"""Solo proceso en primer plano: sin títulos, capturas, audio ni historial."""
import os

PROGRAMMING={'code.exe','devenv.exe','pycharm64.exe','idea64.exe','rider64.exe','androidstudio.exe','studio64.exe'}
GAMES={'minecraft.exe','javaw.exe','valorant-win64-shipping.exe','fortniteclient-win64-shipping.exe',
       'rocketleague.exe','cs2.exe','blasphemous.exe','eldenring.exe','hollow_knight.exe'} - {'javaw.exe'}
MUSIC={'spotify.exe','music.ui.exe','winamp.exe','foobar2000.exe'}
MEDIA={'vlc.exe','mpv.exe','potplayer64.exe','plex.exe'}

def classify(process):
    process=process.lower()
    if process in PROGRAMMING:return 'programming'
    if process in GAMES:return 'game'
    if process in MUSIC:return 'music_app' # Abrir Spotify no demuestra que haya reproducción.
    if process in MEDIA:return 'media' # No permite distinguir película de canción.
    return 'none'

def foreground_process():
    if os.name!='nt':return ''
    import ctypes
    from ctypes import wintypes
    user=ctypes.WinDLL('user32',use_last_error=True);kernel=ctypes.WinDLL('kernel32',use_last_error=True)
    user.GetForegroundWindow.restype=wintypes.HWND
    user.GetWindowThreadProcessId.argtypes=[wintypes.HWND,ctypes.POINTER(wintypes.DWORD)]
    kernel.OpenProcess.argtypes=[wintypes.DWORD,wintypes.BOOL,wintypes.DWORD];kernel.OpenProcess.restype=wintypes.HANDLE
    kernel.QueryFullProcessImageNameW.argtypes=[wintypes.HANDLE,wintypes.DWORD,wintypes.LPWSTR,ctypes.POINTER(wintypes.DWORD)]
    kernel.CloseHandle.argtypes=[wintypes.HANDLE]
    pid=wintypes.DWORD();user.GetWindowThreadProcessId(user.GetForegroundWindow(),ctypes.byref(pid))
    handle=kernel.OpenProcess(0x1000,False,pid.value)
    if not handle:return ''
    try:
        path=ctypes.create_unicode_buffer(32768);size=wintypes.DWORD(len(path))
        if kernel.QueryFullProcessImageNameW(handle,0,path,ctypes.byref(size)):return os.path.basename(path.value).lower()
        return ''
    finally:kernel.CloseHandle(handle)

def snapshot():
    try:kind=classify(foreground_process())
    except (OSError,ValueError):kind='none'
    return {'kind':kind,'source':'foreground_process' if kind!='none' else 'none'}
