@echo off
for /f "usebackq tokens=1,* delims==" %%a in ("%~dp0..\..\script\docker\.env") do if "%%a"=="MAG_DB_PASSWORD" set "MAG_DB_PASSWORD=%%b"
if "%MAG_DB_PASSWORD%"=="" (echo MAG_DB_PASSWORD is not set in script\docker\.env 1>&2 & exit /b 1)
docker exec -i ruoyi-mysql mysql -uroot -p%MAG_DB_PASSWORD% -N < "%~dp0check.sql"