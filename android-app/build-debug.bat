@echo off
cd /d "%~dp0"
if exist "%LOCALAPPDATA%\jdk-17\bin\java.exe" set "JAVA_HOME=%LOCALAPPDATA%\jdk-17"
if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "GRADLE_BIN=%USERPROFILE%\.gradle\wrapper\dists\gradle-8.9-bin\90cnw93cvbtalezasaz0blq0a\gradle-8.9\bin\gradle.bat"
if exist "%GRADLE_BIN%" (
    call "%GRADLE_BIN%" assembleDebug
) else (
    call gradle assembleDebug
)
