@echo off
cd /d "%~dp0"
call mvn clean package || exit /b 1
copy /y target\tea.jar tea.jar
