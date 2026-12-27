@echo off
setlocal EnableDelayedExpansion
title Forever Tabs build
cd /d "%~dp0"

set "GRADLE_VER=8.10.2"
set "MODS=C:\Users\Capta\AppData\Roaming\PrismLauncher\instances\Forever World\minecraft\mods"
set "JRT=C:\Users\Capta\AppData\Roaming\PrismLauncher\java\java-runtime-delta"

rem --- Find a Java 21 to run Gradle (Prism's bundled runtime first) ---
set "JAVA_EXE="
for /f "delims=" %%J in ('dir /b /s "%JRT%\java.exe" 2^>nul') do (
  echo %%J | findstr /i "\\bin\\java.exe" >nul && if not defined JAVA_EXE set "JAVA_EXE=%%J"
)
if not defined JAVA_EXE if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE (
  echo Could not find Java 21. Expected it under %JRT%
  goto fail
)
for %%I in ("%JAVA_EXE%\..\..") do set "JAVA_HOME=%%~fI"
echo Using Java: %JAVA_HOME%

rem --- Download Gradle once ---
if not exist ".gradle-dist\gradle-%GRADLE_VER%\bin\gradle.bat" (
  echo Downloading Gradle %GRADLE_VER% ...
  if not exist ".gradle-dist" mkdir ".gradle-dist"
  curl -L --fail -o ".gradle-dist\gradle.zip" "https://services.gradle.org/distributions/gradle-%GRADLE_VER%-bin.zip" || goto fail
  tar -xf ".gradle-dist\gradle.zip" -C ".gradle-dist" || goto fail
  del ".gradle-dist\gradle.zip"
)

rem --- Build (first run downloads NeoForge/Minecraft and a JDK; takes several minutes) ---
call ".gradle-dist\gradle-%GRADLE_VER%\bin\gradle.bat" build --no-daemon > build.log 2>&1
set ERR=%ERRORLEVEL%
type build.log | findstr /r /c:"BUILD" /c:"error:" /c:"FAILURE"
if not "%ERR%"=="0" goto fail

del /q "%MODS%\forevertabs-*.jar" 2>nul
for %%F in (build\libs\forevertabs-*.jar) do copy /y "%%F" "%MODS%\" >nul || goto fail
echo.
echo SUCCESS: Forever Tabs jar copied to the Forever World mods folder.
echo To undo: delete that jar from the mods folder.
echo.
pause
exit /b 0

:fail
echo.
echo BUILD FAILED. Full output is in build.log in this folder.
echo.
pause
exit /b 1
