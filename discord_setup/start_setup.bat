@echo off
cd /d "%~dp0"
echo [1/2] Installing discord.py...
python -m pip install --quiet --upgrade discord.py audioop-lts
if errorlevel 1 (
    echo Error installing discord.py! Check Python and internet.
    pause
    exit /b 1
)
echo [2/2] Starting VORDEX setup bot...
python setup_bot.py
pause
