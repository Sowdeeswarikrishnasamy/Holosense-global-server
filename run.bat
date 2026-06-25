@echo off
cd /d %~dp0
echo Compiling HolosenseGlobalServer...
javac HolosenseGlobalServer.java
if %errorlevel% neq 0 (
    echo Compilation failed. Check Java installation.
    pause
    exit /b 1
)
echo Starting server at http://localhost:8080 ...
java HolosenseGlobalServer
pause
