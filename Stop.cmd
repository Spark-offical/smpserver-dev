@echo off
cd /d "%~dp0"
python.exe tools\range_server.py stop
if errorlevel 1 pause
