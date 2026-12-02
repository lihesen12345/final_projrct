@echo off
rem ============================================================
rem  Smart Locker System - Build Script
rem  Requires JDK 17+ (tested on JDK 21)
rem  All source files are listed explicitly on purpose:
rem  a @argfile written by "dir" would be encoded in the local
rem  code page, which javac may read as UTF-8 (JDK 18+), and a
rem  project folder with Chinese characters would then break.
rem ============================================================
setlocal
cd /d "%~dp0"

echo ==========================================
echo   [1/2] Cleaning output directory ...
echo ==========================================
if exist out rmdir /s /q out
mkdir out

echo.
echo ==========================================
echo   [2/2] Compiling Java sources ...
echo ==========================================
javac -encoding UTF-8 -Xlint:all -sourcepath src -d out ^
 src\locker\model\Locker.java ^
 src\locker\model\LockerSize.java ^
 src\locker\model\StorageRecord.java ^
 src\locker\service\LockoutTracker.java ^
 src\locker\service\LockerManager.java ^
 src\locker\service\PickupCodeGenerator.java ^
 src\locker\service\PickupOutcome.java ^
 src\locker\service\StoreOutcome.java ^
 src\locker\storage\DataFileException.java ^
 src\locker\storage\LockerRepository.java ^
 src\locker\util\TextTable.java ^
 src\locker\util\TimeFormats.java ^
 src\locker\util\Validators.java ^
 src\locker\app\ConsoleIO.java ^
 src\locker\app\ConsoleApp.java

if errorlevel 1 (
    echo.
    echo [FAILED] Compilation failed. Please check the errors above.
    pause
    exit /b 1
)

echo.
echo [OK] Compilation finished. Class files are in .\out
echo.
echo Next steps:
echo   1) Double-click run.bat        (start the locker terminal)
echo   2) Double-click run-test.bat   (run the self test)
echo.
pause
