@echo off
rem ============================================================
rem  Smart Locker System - Console Terminal
rem  Data file locker_data.txt is created in this folder.
rem ============================================================
setlocal
cd /d "%~dp0"

if not exist out\locker\app\ConsoleApp.class (
    echo [ERROR] .\out\locker\app\ConsoleApp.class not found.
    echo         Please run build.bat first.
    pause
    exit /b 1
)

echo Starting the smart locker terminal ...
echo Press Ctrl+C to stop at any time.
echo.
java -cp out locker.app.ConsoleApp

echo.
pause
