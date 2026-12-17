@echo off
setlocal
cd /d "%~dp0"
python -m PyInstaller --noconfirm --clean --onefile --windowed --name NovaControl-PC --icon assets\novacontrol.ico --collect-all vgamepad --paths . windows_app.py
if errorlevel 1 (
    echo Build failed. Ensure pyinstaller, PySide6, and vgamepad are installed.
    exit /b 1
)
echo Build complete: %~dp0dist\NovaControl-PC.exe
