@echo off
setlocal
set MAVEN_VERSION=3.9.9
set SCRIPT_DIR=%~dp0
set MVN_HOME=%SCRIPT_DIR%.mvn\apache-maven-%MAVEN_VERSION%
set MVN_BIN=%MVN_HOME%\bin\mvn.cmd
if exist "%MVN_BIN%" goto run
powershell -NoProfile -ExecutionPolicy Bypass -Command "& { $ErrorActionPreference='Stop'; $root='%SCRIPT_DIR%'; $ver='%MAVEN_VERSION%'; $zip=Join-Path $root '.mvn\apache-maven.zip'; $dst=Join-Path $root '.mvn'; New-Item -ItemType Directory -Force -Path $dst | Out-Null; $url='https://archive.apache.org/dist/maven/maven-3/' + $ver + '/binaries/apache-maven-' + $ver + '-bin.zip'; Write-Host ('Descargando Maven ' + $ver + '...'); Invoke-WebRequest -Uri $url -OutFile $zip; Expand-Archive -Force -Path $zip -DestinationPath $dst; Remove-Item -Force $zip }"
:run
call "%MVN_BIN%" %*

