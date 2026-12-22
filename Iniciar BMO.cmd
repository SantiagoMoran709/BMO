@echo off
cd /d "%~dp0"
python iniciar_bmo.py
if errorlevel 1 pause
