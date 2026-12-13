@echo off
cd /d "%~dp0"
set JAR=lib\mysql-connector-j-9.5.0.jar
if not exist "%JAR%" (
    echo MySQL Connector/J not found. Downloading it now...
    if not exist lib mkdir lib
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/com/mysql/mysql-connector-j/9.5.0/mysql-connector-j-9.5.0.jar' -OutFile '%JAR%'"
    if errorlevel 1 (
        echo Download failed. Check your internet connection and try again.
        pause
        exit /b 1
    )
)
echo Compiling project...
javac -encoding UTF-8 -cp ".;%JAR%" StudentManagementPro.java
if errorlevel 1 (
    echo Compilation failed. Check the errors above.
    pause
    exit /b 1
)
echo Starting Student Management and Performance System...
java -cp ".;%JAR%" StudentManagementPro
pause
