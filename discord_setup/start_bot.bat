@echo off
cd /d "%~dp0"
echo [1/2] Checking discord.py...
python -m pip install --quiet --upgrade discord.py aiohttp audioop-lts
echo [2/2] Starting VORDEX Auto-Bot...
python vordex_bot.py
pause
