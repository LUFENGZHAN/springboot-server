@echo off
chcp 65001 >nul
setlocal
rem One-click database initialization for practice-web (Windows).
rem Reads DB config from application-secret.yml / application-local.yml automatically.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0init-db.ps1" %*
echo.
pause
