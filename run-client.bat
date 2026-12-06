@echo off
REM Lance un client QuizArena (en lancer plusieurs pour jouer à plusieurs).
chcp 65001 > nul
set JAVA=java
if defined JAVA_HOME set JAVA="%JAVA_HOME%\bin\java"
start "QuizArena" %JAVA% -jar "%~dp0quiz-client\target\quiz-client.jar"
