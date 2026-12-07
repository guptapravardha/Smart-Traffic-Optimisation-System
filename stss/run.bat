
@echo off
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    echo Java JDK was not found.
    pause
    exit /b 1
)

echo Compiling Smart Traffic Signal System...

if exist out rmdir /s /q out
mkdir out

javac -nowarn -cp "lib/*" -d out src\traffic\*.java

if errorlevel 1 (
    echo Compilation failed.
    pause
    exit /b 1
)

echo Starting Smart Traffic Signal System...
start "" http://localhost:8090

java -cp "out;lib/*" traffic.Main 8090

pause
