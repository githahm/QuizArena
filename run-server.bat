@echo off
REM Lance le serveur QuizArena. Options possibles, ex. :
REM   run-server.bat --host=192.168.1.10
REM   run-server.bat --broker=tcp://localhost:61616
chcp 65001 > nul
set JAVA=java
if defined JAVA_HOME set JAVA="%JAVA_HOME%\bin\java"
%JAVA% -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "%~dp0quiz-server\target\quiz-server.jar" %*
