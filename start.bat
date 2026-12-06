@echo off
setlocal
if not exist "%~dp0runtime\bin\javaw.exe" (
    echo Bundled Java runtime not found. Extract the entire ZIP first.
    pause
    exit /b 1
)
if not exist "%~dp0jar-starter.jar" (
    echo jar-starter.jar not found. Extract the entire ZIP first.
    pause
    exit /b 1
)
pushd "%~dp0"
if errorlevel 1 exit /b 1
start "" "%~dp0runtime\bin\javaw.exe" -jar "%~dp0jar-starter.jar"
set "launcherExit=%errorlevel%"
popd
exit /b %launcherExit%
