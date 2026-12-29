@echo off
cd /d "%~dp0"
start "Discord Bridge" python.exe tools\discord_bridge.py
python.exe tools\range_server.py
if errorlevel 1 pause
