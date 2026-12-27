@echo off
cd /d "%~dp0"
python.exe tools\range_server.py
if errorlevel 1 pause
