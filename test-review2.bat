@echo off
setlocal
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java compiler (javac) not found. Install JDK 17 or newer.
    pause
    exit /b 1
)

if not exist test-build-r2 mkdir test-build-r2
echo Compiling Review 2 Servlets and automated test suite...
javac --release 17 -encoding UTF-8 -cp "lib/*" -d test-build-r2 src\quiz\*.java src\quiz\servlet\*.java test\quiz\Review2ServletTest.java
if errorlevel 1 (
    echo [ERROR] Compilation failed.
    pause
    exit /b 1
)

echo Running Review 2 automated checks (uses temporary in-memory DB)...
echo.
java -cp "test-build-r2;lib/*" quiz.Review2ServletTest
pause
