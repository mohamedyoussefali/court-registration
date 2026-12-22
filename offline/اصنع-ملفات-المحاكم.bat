@echo off
rem ===========================================================================
rem  اصنع-ملفات-المحاكم.bat
rem  بيصنع نسخة صغيرة لكل محكمة من courts.csv (اسم المحكمة جواها)،
rem  وكل نسخة تطلع كـ zip جوه فولدر per-court.
rem  شغّله بعد ما تظبط أسماء المحاكم في courts.csv.
rem ===========================================================================
setlocal EnableExtensions
chcp 65001 >nul
cd /d "%~dp0"

echo.
echo   بيصنع ملفات المحاكم من courts.csv ...
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tool\make-per-court.ps1" -Root "%~dp0"
if errorlevel 1 (
    echo.
    echo   [x] حصل خطأ. اتأكد إن PowerShell شغال على الجهاز ده.
    echo.
    pause
    exit /b 1
)
echo.
echo   خلص. الملفات في فولدر per-court جنب الأداة.
echo.
pause
exit /b 0
