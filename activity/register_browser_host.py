"""Registro voluntario y por usuario, después de cargar la extensión y copiar su ID."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import winreg

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--extension-id');parser.add_argument('--prepare-only',action='store_true');args=parser.parse_args()
    if args.extension_id and not re.fullmatch('[a-p]{32}',args.extension_id):raise ValueError('ID de extensión inválido')
    if not args.extension_id and not args.prepare_only:parser.error('Indica el ID mostrado por Chrome o Edge')
    root=Path(__file__).resolve().parents[1];private=Path(os.environ['LOCALAPPDATA'])/'BMO/private/browser-host';private.mkdir(parents=True,exist_ok=True)
    python=Path(os.environ['LOCALAPPDATA'])/'BMO/activity-env/Scripts/python.exe'
    literal=lambda value:json.dumps(str(value),ensure_ascii=True)
    source='''using System;using System.Diagnostics;using System.Threading.Tasks;
class Launcher {static void Main() {var start=new ProcessStartInfo {FileName=PYTHON,Arguments=SCRIPT,UseShellExecute=false,CreateNoWindow=true,RedirectStandardInput=true,RedirectStandardOutput=true,RedirectStandardError=true};
using(var process=Process.Start(start)) {var incoming=Console.OpenStandardInput().CopyToAsync(process.StandardInput.BaseStream);incoming.ContinueWith(t=>{try{process.StandardInput.Close();}catch{}});process.StandardError.BaseStream.CopyToAsync(System.IO.Stream.Null);var outgoing=process.StandardOutput.BaseStream.CopyToAsync(Console.OpenStandardOutput());outgoing.Wait();try{process.Kill();}catch{}}}}'''
    source=source.replace('PYTHON',literal(python)).replace('SCRIPT',literal('"'+str(root/'activity/native_host.py')+'"'))
    cs=private/'Launcher.cs';cs.write_text(source,encoding='utf-8');exe=private/'bmo-native-host.exe'
    compiler=Path(os.environ['WINDIR'])/'Microsoft.NET/Framework64/v4.0.30319/csc.exe'
    subprocess.run([str(compiler),'/nologo','/target:exe','/out:'+str(exe),str(cs)],check=True)
    manifest=private/'local.bmo.media.json'
    manifest.write_text(json.dumps({'name':'local.bmo.media','description':'BMO local media metadata','path':str(exe),'type':'stdio',
        'allowed_origins':['chrome-extension://'+args.extension_id+'/'] if args.extension_id else []},indent=2),encoding='utf-8')
    if args.prepare_only:print('Preparado sin registrar: '+str(exe));return
    for browser in ('Google/Chrome','Microsoft/Edge'):
        with winreg.CreateKey(winreg.HKEY_CURRENT_USER,('Software/'+browser+'/NativeMessagingHosts/local.bmo.media').replace('/',chr(92))) as key:winreg.SetValueEx(key,'',0,winreg.REG_SZ,str(manifest))
    print('Puente nativo registrado para la extensión indicada, solo en tu usuario.')

if __name__=='__main__':main()
