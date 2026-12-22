"""Recuperación conservadora de un daemon ADB atascado, sin reiniciar BMO."""
import os
import subprocess
import time

def present_usb(serial):
    """Confirma hardware presente en el árbol PnP, no solo una entrada histórica."""
    if os.name!='nt':return False
    import ctypes
    import winreg
    from ctypes import wintypes
    api=ctypes.WinDLL('cfgmgr32')
    locate=api.CM_Locate_DevNodeW;locate.argtypes=[ctypes.POINTER(wintypes.DWORD),wintypes.LPWSTR,wintypes.ULONG];locate.restype=wintypes.ULONG
    try:
        with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE,r'SYSTEM\CurrentControlSet\Enum\USB') as root:
            index=0
            while True:
                try:vendor=winreg.EnumKey(root,index);index+=1
                except OSError:break
                if not vendor.startswith('VID_'):continue
                try:
                    with winreg.OpenKey(root,vendor) as key:
                        child=0
                        while True:
                            try:name=winreg.EnumKey(key,child);child+=1
                            except OSError:break
                            if name.lower()!=serial.lower():continue
                            dev=wintypes.DWORD();instance=ctypes.create_unicode_buffer('USB\\'+vendor+'\\'+name)
                            if locate(ctypes.byref(dev),instance,0)==0:return True
                except OSError:continue
    except OSError:pass
    return False

class Recovery:
    def __init__(self):self.missing_since=None;self.last_attempt=-1000.;self.restarts=0
    def step(self,serial,state,run,present=present_usb,now=None):
        now=time.monotonic() if now is None else now
        if state in ('conectado','enlace restaurado'):
            self.missing_since=None;return state
        if self.missing_since is None:self.missing_since=now
        if now-self.missing_since<15 or now-self.last_attempt<300:return state
        try:
            if not present(serial):return state
            # No cerrar una sesión de depuración de otra aplicación/dispositivo.
            # Una autorización pendiente tampoco se resuelve reiniciando el daemon.
            rows=[line.split() for line in run('devices').splitlines()[1:] if line.strip()]
            if rows and not all(len(row)>=2 and row[0]==serial and row[1]=='offline' for row in rows):return state
            self.last_attempt=now
            run('kill-server');run('start-server');self.restarts+=1
            return 'puente ADB recuperado; reconectando'
        except (OSError,subprocess.SubprocessError):self.last_attempt=now;return state
