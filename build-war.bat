@echo off
setlocal
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java compiler (javac) not found. Install JDK 17 or newer.
    pause
    exit /b 1
)

if exist war-staging rmdir /s /q war-staging
mkdir war-staging\WEB-INF\classes\database
mkdir war-staging\WEB-INF\lib

echo Compiling classes for Apache Tomcat 9 WAR package...
javac --release 17 -encoding UTF-8 -cp "lib/*" -d war-staging\WEB-INF\classes src\quiz\*.java src\quiz\servlet\*.java
if errorlevel 1 (
    echo [ERROR] Compilation failed.
    pause
    exit /b 1
)

copy /y webapp\WEB-INF\web.xml war-staging\WEB-INF\web.xml >nul
copy /y database\schema.sql war-staging\WEB-INF\classes\database\schema.sql >nul
copy /y database\web-schema.sql war-staging\WEB-INF\classes\database\web-schema.sql >nul
copy /y lib\h2-2.3.232.jar war-staging\WEB-INF\lib\ >nul
copy /y lib\postgresql-42.7.13.jar war-staging\WEB-INF\lib\ >nul

jar --create --file ROOT.war -C war-staging .
if errorlevel 1 (
    echo [ERROR] Failed to package ROOT.war.
    pause
    exit /b 1
)

echo.
echo [SUCCESS] Built ROOT.war!
echo To deploy on Apache Tomcat 9:
echo   1. Copy ROOT.war into Tomcat's webapps\ folder (backup/remove existing ROOT folder first).
echo   2. Start Tomcat (bin\startup.bat).
echo   3. Open http://localhost:8080 in your browser.
pause
