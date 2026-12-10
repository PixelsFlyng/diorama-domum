@echo off
rem Fija la cache de Gradle local del proyecto y usa el JRE 21 de CurseForge para correr Gradle; llama al wrapper.
setlocal
set "GRADLE_USER_HOME=%~dp0.gradle-home"
set "JAVA_HOME=N:\Games\Curseforge\Minecraft\Install\java\Jre_21"
call "%~dp0gradlew.bat" %*
