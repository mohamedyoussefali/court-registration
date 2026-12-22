@echo off
rem Court registration - run on Windows.
rem 1) Put a jdk-17 (or jre-17) folder next to this file and it is used automatically.
rem 2) Otherwise Java 11+ from PATH is used.
setlocal
chcp 65001 >nul
cd /d "%~dp0"

set "APP_PORT=8080"
rem A port can be passed as the first argument: run.bat 9191
if not "%~1"=="" set "APP_PORT=%~1"
set "JAR=%~dp0court-registration.jar"
set "JAVA="

rem --- a jdk/jre folder sitting next to this file wins; jdk is preferred over jre ---
for /d %%D in ("%~dp0jre*") do if not defined JAVA if exist "%%~fD\bin\java.exe" set "JAVA=%%~fD\bin\java.exe"
for /d %%D in ("%~dp0jdk*") do if not defined JAVA if exist "%%~fD\bin\java.exe" set "JAVA=%%~fD\bin\java.exe"

rem --- otherwise java from PATH ---
if not defined JAVA (
  where java >nul 2>&1
  if errorlevel 1 (
    echo.
    echo Java was not found.
    echo Either install Java 11 or newer from https://adoptium.net
    echo or drop a jdk-17 folder next to this file.
    echo.
    pause
    exit /b 1
  )
  set "JAVA=java"
)

if not exist "%JAR%" (
  echo.
  echo court-registration.jar is not in this folder.
  echo Put run.bat, court-registration.jar and courts.csv together in one folder.
  echo.
  pause
  exit /b 1
)

echo.
echo Court registration  -  port %APP_PORT%  -  Java: %JAVA%
echo Page opens by itself when the server is ready: http://127.0.0.1:%APP_PORT%
echo Close this window to stop the server.
echo.

rem --- open the page once the server answers /health (max 60s) ---
start "" /min powershell -NoProfile -ExecutionPolicy Bypass -Command "for($i=0;$i -lt 120;$i++){ try { (New-Object Net.WebClient).DownloadString('http://127.0.0.1:%APP_PORT%/health') | Out-Null; Start-Process 'http://127.0.0.1:%APP_PORT%/'; exit } catch { Start-Sleep -Milliseconds 500 } }"

"%JAVA%" -jar "%JAR%" --port %APP_PORT%

echo.
echo The server stopped. Any error is above this line.
echo Database: %~dp0court-registration.db
pause
endlocal
