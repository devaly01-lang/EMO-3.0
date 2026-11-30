@echo off
setlocal
set GRADLE_VERSION=8.11.1
set BASE=%USERPROFILE%\.gradle\emo-bootstrap
set DIST=%BASE%\gradle-%GRADLE_VERSION%
set INSTALLED=
where gradle >nul 2>nul
if %ERRORLEVEL% EQU 0 for /f "tokens=2" %%V in ('gradle --version ^| findstr /R /C:"^Gradle "') do set INSTALLED=%%V
if "%INSTALLED%"=="%GRADLE_VERSION%" goto use_system
if not exist "%DIST%\bin\gradle.bat" (
  if not exist "%BASE%" mkdir "%BASE%"
  echo Downloading Gradle %GRADLE_VERSION% (first run only)...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%BASE%\gradle.zip'; Expand-Archive -LiteralPath '%BASE%\gradle.zip' -DestinationPath '%BASE%' -Force; Remove-Item '%BASE%\gradle.zip'"
  if errorlevel 1 exit /b 1
)
call "%DIST%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
:use_system
gradle %*
exit /b %ERRORLEVEL%
