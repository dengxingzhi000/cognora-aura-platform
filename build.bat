@echo off
setlocal
rem Select a JDK 25 install: prefer the dev-box ~/.jdks layout, then JAVA_HOME.
set "JDK25="
if exist "%USERPROFILE%\.jdks" (
  for /d %%D in ("%USERPROFILE%\.jdks\graalvm-jdk-25*") do if not defined JDK25 set "JDK25=%%~fD"
  for /d %%D in ("%USERPROFILE%\.jdks\temurin-25*") do if not defined JDK25 set "JDK25=%%~fD"
  for /d %%D in ("%USERPROFILE%\.jdks\jdk-25*") do if not defined JDK25 set "JDK25=%%~fD"
)
if defined JDK25 set "JAVA_HOME=%JDK25%"
if not defined JAVA_HOME goto no_jdk
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "JAVA_VER="
for /f "tokens=3" %%V in ('java -version 2^>^&1 ^| findstr /i "version"') do set "JAVA_VER=%%~V"
if not "%JAVA_VER:~0,3%"=="25." goto wrong_jdk
call "C:\Users\Deng\.m2\wrapper\dists\apache-maven-3.10.3-bin\apache-maven-3.10.3\bin\mvn.cmd" clean compile -f com.scm.parent/pom.xml -DskipTests
exit /b %ERRORLEVEL%

:no_jdk
echo [build] JDK 25 not found. Install it under "%USERPROFILE%\.jdks" or set JAVA_HOME to a JDK 25. 1>&2
exit /b 1

:wrong_jdk
echo [build] JDK 25 required, but JAVA_HOME points to Java %JAVA_VER% at %JAVA_HOME%. 1>&2
exit /b 1
