@echo off
rem شغّل البرنامج على ويندوز: دبل كليك على الملف ده. يحتاج Java 11 أو أحدث.
chcp 65001 >nul
cd /d "%~dp0"
java -jar court-registration.jar --port 8080
echo.
echo The server stopped. Read any error above.
pause
