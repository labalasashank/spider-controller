@echo off
cd /d "%~dp0"
if not exist ".venv\Scripts\python.exe" (
    echo Creating Python virtual environment...
    py -m venv .venv
    .venv\Scripts\python.exe -m pip install -r requirements.txt
)
echo Requesting Administrator permission so SendInput works inside MilesMorales.exe (RUNASADMIN)...
powershell -NoProfile -Command "Start-Process -FilePath '%~dp0.venv\Scripts\pythonw.exe' -ArgumentList 'main.py','--gui' -WorkingDirectory '%~dp0' -Verb RunAs"
