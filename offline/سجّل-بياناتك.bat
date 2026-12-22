@echo off
rem ===========================================================================
rem  سجّل-بياناتك.bat — أداة تسجيل بيانات موظفي المحاكم (وزارة العدل)
rem  من غير إنترنت، من غير تثبيت، من غير صلاحيات مسؤول.
rem  بتقرا بيانات الجهاز من أوامر ويندوز نفسها (route / ipconfig / getmac)،
rem  وبتفتح صفحة محلية في المتصفح عشان الكتابة العربية تطلع صح،
rem  والصفحة بتنزّل ملف لكل موظف يتبعت على واتساب للمسؤول.
rem ===========================================================================
setlocal EnableExtensions EnableDelayedExpansion
chcp 65001 >nul
cd /d "%~dp0"
title تسجيل بيانات الموظف - وزارة العدل

set "ROOT=%~dp0"
set "MODE=%~1"
if /i "%MODE%"=="/console" goto console

set "FIXED="
if exist "%ROOT%court-fixed.txt" (
    for /f "usebackq delims=" %%C in ("%ROOT%court-fixed.txt") do (
        if not "%%C"=="" if "!FIXED!"=="" set "FIXED=%%C"
    )
)

if not exist "%ROOT%courts.csv" (
    echo.
    echo   [x] ملف courts.csv مش موجود جنب الأداة.
    echo       فكّ ضغط الحزمة كلها في فولدر واحد وشغّل الملف من جواه.
    echo.
    pause
    exit /b 1
)

echo.
echo   بقرا بيانات الجهاز ...
echo.

rem ---------------------------------------------------------------- facts
rem The default route with the lowest metric is the real adapter. Virtual
rem adapters (Hyper-V, WSL, Radmin, VMware, TAP/TUN, VPN) carry a high metric
rem or no default route at all, so the lowest one is the physical card.
set "BESTM=999999"
set "GW="
set "IFIP="
for /f "tokens=1-5" %%a in ('route print -4 2^>nul ^| findstr /b /r /c:"^ *0\.0\.0\.0"') do (
    if "%%a"=="0.0.0.0" if "%%b"=="0.0.0.0" (
        set "M=%%e"
        if !M! LSS !BESTM! (
            set "BESTM=!M!"
            set "GW=%%c"
            set "IFIP=%%d"
        )
    )
)

set "DESC="
set "MAC="
set "ADAPTER="
set "OS="
for /f "tokens=1* delims==" %%k in ('wmic os get Caption /value 2^>nul ^| findstr /b /c:"Caption="') do set "OS=%%l"
if "%OS%"=="" for /f "tokens=2 delims=[]" %%v in ('ver') do set "OS=%%v"

if not "%IFIP%"=="" (
    set "INBLOCK="
    for /f "usebackq delims=" %%L in (`ipconfig /all 2^>nul`) do (
        set "LINE=%%L"
        if not "!LINE!"=="" (
            if "!LINE:~0,1!" NEQ " " (
                set "ADAPTER=!LINE!"
                set "INBLOCK="
            )
            echo !LINE! | findstr /c:"%IFIP%" >nul && set "INBLOCK=1"
            if "!INBLOCK!"=="1" (
                echo !LINE! | findstr /b /c:"Description" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "DESC=%%l"
                echo !LINE! | findstr /b /c:"Physical Address" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "MAC=%%l"
                echo !LINE! | findstr /c:"الوصف" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "DESC=%%l"
                echo !LINE! | findstr /c:"العنوان الفعلي" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "MAC=%%l"
            )
        )
    )
)
if not "%DESC%"=="" set "DESC=%DESC:~1%"
if not "%MAC%"=="" set "MAC=%MAC:~1%"
if not "%ADAPTER%"=="" set "ADAPTER=%ADAPTER::=%"
if not "%ADAPTER%"=="" set "ADAPTER=%ADAPTER: =%"

if "%IFIP%"=="" (
    echo   [x] مقدرتش أقرا آي بي الجهاز. اتأكد إن الشبكة متوصلة وجرب تاني.
    echo.
    pause
    exit /b 1
)

echo   الكمبيوتر     : %COMPUTERNAME%
echo   الكارت        : %ADAPTER% %DESC%
echo   آي بي الجهاز  : %IFIP%
echo   بوابة الشبكة  : %GW%
echo   MAC الكارت    : %MAC%
echo.

rem ---------------------------------------------------------------- the page
set "WORK=%TEMP%\court-tool"
if not exist "%WORK%" mkdir "%WORK%" >nul 2>nul
copy /y "%ROOT%tool\form.html" "%WORK%\form.html" >nul

> "%WORK%\courts.js" echo window.COURTS_TEXT = `
type "%ROOT%courts.csv" >> "%WORK%\courts.js"
>> "%WORK%\courts.js" echo `;
> "%WORK%\facts.js" echo window.FACTS = {computer:"%COMPUTERNAME%",ip:"%IFIP%",gateway:"%GW%",adapter:"%ADAPTER% %DESC%",mac:"%MAC%",windows:"%OS%",fixedCourt:"%FIXED%",courtNumber:"00"};

start "" "%WORK%\form.html" >nul 2>nul
if errorlevel 1 goto console

echo ============================================================
echo   الصفحة اتفتحت في المتصفح.
echo.
echo   1) اختار المحكمة أو الجهة.
echo   2) اكتب اسمك ورقم الواتساب (11 رقم).
echo   3) لو الجهاز عليه أكتر من موظف: اضغط «+ موظف آخر» قبل الحفظ.
echo   4) اضغط «حفظ وتنزيل الملفات».
echo.
echo   الملفات بتنزل في فولدر التنزيلات (Downloads).
echo   ابعتها على واتساب للمسؤول كـ «مستند».
echo ============================================================
echo.
echo   لو الصفحة مفتتحتش، شغّل:  سجّل-بياناتك.bat /console
echo.
timeout /t 20 >nul
exit /b 0

rem ---------------------------------------------------------------- fallback
:console
echo.
echo ============================================================
echo   الوضع البسيط (من غير متصفح)
echo ============================================================
set "COURT=%FIXED%"
if "%COURT%"=="" (
    set /p "COURT=  اسم المحكمة أو الجهة: "
)
if "%COURT%"=="" (
    echo   [x] لازم اسم المحكمة.
    pause
    exit /b 1
)
set /a COUNT=0
:person
set "PERSON="
set "PHONE="
set /p "PERSON=  اسم الموظف: "
if "%PERSON%"=="" (
    echo   [x] الاسم فاضي.
    goto :finish
)
set /p "PHONE=  رقم الواتساب (11 رقم): "
echo %PHONE%| findstr /r /c:"^01[0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]$" >nul
if errorlevel 1 (
    echo   [x] الرقم لازم 11 رقم ويبدأ بـ 01.
    goto :finish
)
set /a COUNT+=1
for /f "tokens=2 delims==" %%d in ('wmic os get LocalDateTime /value 2^>nul ^| findstr "="') do set "STAMP=%%d"
if "%STAMP%"=="" set "STAMP=20260101000000.000000+000"
set "OUT=%ROOT%court-00__%COMPUTERNAME%__%STAMP:~0,8%-%STAMP:~8,4%.txt"
if %COUNT% GTR 1 set "OUT=%ROOT%court-00__%COMPUTERNAME%__%STAMP:~0,8%-%STAMP:~8,4%-%COUNT%.txt"
> "%OUT%" echo المحكمة = %COURT%
>> "%OUT%" echo الكمبيوتر = %COMPUTERNAME%
>> "%OUT%" echo الموظف = %PERSON%
>> "%OUT%" echo الواتساب = %PHONE%
>> "%OUT%" echo آي بي الجهاز = %IFIP%
>> "%OUT%" echo بوابة الشبكة = %GW%
>> "%OUT%" echo الكارت = %ADAPTER% %DESC%
>> "%OUT%" echo MAC الكارت = %MAC%
>> "%OUT%" echo ويندوز = %OS%
>> "%OUT%" echo وقت القراءة = %STAMP:~0,4%-%STAMP:~4,2%-%STAMP:~6,2%T%STAMP:~8,2%:%STAMP:~10,2%:%STAMP:~12,2%
>> "%OUT%" echo نسخة الأداة = 1
echo   تم حفظ الملف: %OUT%
set /p "MORE=  فيه موظف تاني على نفس الجهاز؟ (y/n): "
if /i "%MORE%"=="y" goto person

:finish
echo.
echo   الملفات اتحفظت في فولدر الأداة. ابعتها على واتساب للمسؤول.
echo.
start "" explorer.exe "%ROOT%"
pause
exit /b 0
