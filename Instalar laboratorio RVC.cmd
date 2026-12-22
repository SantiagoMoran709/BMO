@echo off
cd /d "%~dp0"
python -m voice_lab.setup
if errorlevel 1 pause
