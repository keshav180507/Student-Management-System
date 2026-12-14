@echo off
cd /d "%~dp0"
if not exist "lib\mysql-connector-j-9.5.0.jar" (
 echo Copy mysql-connector-j-9.5.0.jar into the lib folder first.
 pause
 exit /b 1
)
javac -encoding UTF-8 -cp ".;lib\mysql-connector-j-9.5.0.jar" StudentManagementPro.java
if errorlevel 1 (echo Compilation failed.&pause&exit /b 1)
java -cp ".;lib\mysql-connector-j-9.5.0.jar" StudentManagementPro
pause
