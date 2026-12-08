@echo off
cd /d "%~dp0"
javac -encoding UTF-8 ScreenOverlayLoupe.java
if errorlevel 1 (
    pause
    exit /b 1
)
java ScreenOverlayLoupe
pause