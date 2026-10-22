@echo off
docker exec -i ruoyi-mysql mysql -uroot -pMagDB@2026 -N < "%~dp0check.sql"