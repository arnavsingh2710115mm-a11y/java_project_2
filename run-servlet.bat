@echo off
setlocal
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java compiler (javac) not found.
    echo Please install JDK 17 or newer (for example, Adoptium Temurin JDK 17) and add its bin folder to PATH.
    pause
    exit /b 1
)

if not exist build-servlet mkdir build-servlet
echo Compiling Java Quiz Platform (Review 2 Servlet Edition)...
javac --release 17 -encoding UTF-8 -cp "lib/*" -d build-servlet src\quiz\*.java src\quiz\servlet\*.java
if errorlevel 1 (
    echo [ERROR] Compilation failed. See the error messages above.
    pause
    exit /b 1
)

echo.
echo Starting Review 2 Servlet Container on http://localhost:8080 ...
echo Keep this window open while using the browser. Press Ctrl+C to stop.
echo.
java -cp "build-servlet;lib/*" quiz.servlet.ServletContainer
pause
