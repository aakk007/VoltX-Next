@echo off
setlocal
set "REPO=%~dp0"
set "GIT_EXE=%REPO%tools\mingit\cmd\git.exe"
if not exist "%GIT_EXE%" (
    echo [git.cmd] MinGit not found: %GIT_EXE%
    echo Install Git for Windows, or edit this wrapper to point at git.exe.
    exit /b 1
)
"%GIT_EXE%" -C "%REPO%." %*
