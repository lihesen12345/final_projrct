@echo off
rem ============================================================
rem  Smart Locker System - Automated Self Test
rem  Compiles test\LockerSelfTest.java and runs every check.
rem  Exit code 0 means all checks passed.
rem ============================================================
setlocal
cd /d "%~dp0"

if not exist out\locker\app\ConsoleApp.class (
    echo [ERROR] .\out not found. Please run build.bat first.
    pause
    exit /b 1
)

echo Compiling test class ...
javac -encoding UTF-8 -cp out -d out test\LockerSelfTest.java
if errorlevel 1 (
    echo [FAILED] Test compilation failed.
    pause
    exit /b 1
)

echo.
echo ==========================================
echo   Running locker self test ...
echo ==========================================
java -cp out locker.test.LockerSelfTest
set RESULT=%errorlevel%

echo.
if "%RESULT%"=="0" (
    echo [OK] All self test checks passed.
) else (
    echo [FAILED] Some checks did not pass. Exit code = %RESULT%
)
pause
exit /b %RESULT%
