@echo off
title Student Information System

echo Compiling Student Information System...

javac -cp ".;lib/mysql-connector-j-26.10.0.jar" *.java

if errorlevel 1 (
    echo Compilation failed!
    pause
    exit /b 1
)

echo Starting Student Information System...

java -cp ".;lib/mysql-connector-j-26.10.0.jar" Main

pause