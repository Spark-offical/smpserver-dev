@echo off
cd /d "%~dp0"
python.exe tools\discord_notify.py announce
pause
