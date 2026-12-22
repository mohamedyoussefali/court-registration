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
rem The adapter is the one that owns the DEFAULT ROUTE (0.0.0.0/0), never the first
rem adapter that happens to appear in ipconfig. Routes are tried in metric order and an
rem interface is skipped when its address is a virtual one: Radmin (26.x), WSL/Hyper-V
rem (172.16-31.x), VirtualBox host-only (192.168.56.x), loopback and the 169.254 range.
set "BESTM=999999"
set "GW="
set "IFIP="
set "IFMET="
for /f "tokens=1-5" %%a in ('route print -4 2^>nul ^| findstr /r /c:"^ *0\.0\.0\.0  *0\.0\.0\.0"') do (
    set "CAND=%%d"
    set "MET=%%e"
    call :UsableIp "!CAND!"
    if "!USABLE!"=="1" (
        if !MET! LSS !BESTM! (
            set "BESTM=!MET!"
            set "GW=%%c"
            set "IFIP=!CAND!"
            set "IFMET=!MET!"
        )
    )
)

rem ---- the ipconfig block that owns that address: description, MAC, gateway, adapter name
set "DESC="
set "MAC="
set "ADAPTER="
set "BLK_NAME="
set "BLK_DESC="
set "BLK_MAC="
set "BLK_IP="
set "BLK_GW="
if not "%IFIP%"=="" (
    for /f "usebackq delims=" %%L in (`ipconfig /all 2^>nul`) do (
        set "LINE=%%L"
        if "!LINE!"=="" (
            if "!BLK_IP!"=="%IFIP%" call :TakeBlock
            set "BLK_NAME="
            set "BLK_DESC="
            set "BLK_MAC="
            set "BLK_IP="
            set "BLK_GW="
        ) else (
            if "!LINE:~0,1!" NEQ " " set "BLK_NAME=!LINE!"
            echo !LINE! | findstr /c:"Description" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "BLK_DESC=%%l"
            echo !LINE! | findstr /c:"Physical Address" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do set "BLK_MAC=%%l"
            echo !LINE! | findstr /c:"IPv4 Address" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do (
                set "V=%%l"
                set "V=!V: =!"
                set "V=!V:(Preferred)=!"
                set "V=!V:(Temporary)=!"
                set "BLK_IP=!V!"
            )
            echo !LINE! | findstr /c:"Default Gateway" >nul && for /f "tokens=1* delims=:" %%k in ("!LINE!") do (
                set "V=%%l"
                set "V=!V: =!"
                set "BLK_GW=!V!"
            )
        )
    )
    if "!BLK_IP!"=="%IFIP%" call :TakeBlock
)
if defined DESC set "DESC=%DESC:~1%"
if defined MAC set "MAC=%MAC:~1%"
if defined ADAPTER set "ADAPTER=%ADAPTER::=%"
if not "%GW%"=="" set "GW=%GW: =%"

rem ---- the windows version, and a hard check that nothing partial gets through
set "OS="
for /f "tokens=1* delims==" %%k in ('wmic os get Caption /value 2^>nul ^| findstr /b /c:"Caption="') do set "OS=%%l"
if "%OS%"=="" for /f "tokens=2 delims=[]" %%v in ('ver') do set "OS=%%v"

call :UsableIp "%IFIP%"
if not "%USABLE%"=="1" (
    echo.
    echo   [x] مقدرتش أحدد كارت الشبكة الحقيقي ولا عنوانه.
    echo       شغّل الأداة التانية: سجّل-بياناتك.hta
    echo       أو اتأكد إن الجهاز متوصل بالشبكة، وجرب تاني.
    echo.
    pause
    exit /b 1
)

echo   الكمبيوتر     : %COMPUTERNAME%
echo   الكارت        : %ADAPTER%  %DESC%
echo   آي بي الجهاز  : %IFIP%
echo   بوابة الشبكة  : %GW%   (metric %IFMET%)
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

:UsableIp
rem USABLE=1 only for a well-formed IPv4 that is not a virtual adapter's address.
set "USABLE=0"
set "T=%~1"
if "%T%"=="" goto :eof
echo %T%| findstr /r /c:"^[0-9][0-9]*\.[0-9][0-9]*\.[0-9][0-9]*\.[0-9][0-9]*$" >nul || goto :eof
for /f "tokens=1-3 delims=." %%a in ("%T%") do (
    set "O1=%%a"
    set "O2=%%b"
    set "O3=%%c"
)
if "%O1%"=="0" goto :eof
if "%O1%"=="127" goto :eof
if "%O1%"=="169" if "%O2%"=="254" goto :eof
if "%O1%"=="26" goto :eof
if "%O1%"=="172" if %O2% GEQ 16 if %O2% LEQ 31 goto :eof
if "%O1%"=="192" if "%O2%"=="168" if "%O3%"=="56" goto :eof
set "USABLE=1"
goto :eof

:TakeBlock
rem The block that matched the default-route address: trim it and keep its values.
set "ADAPTER=%BLK_NAME%"
set "DESC=%BLK_DESC%"
set "MAC=%BLK_MAC%"
set "TMP=!BLK_GW!"
if defined TMP set "GW=!TMP:~1!"
goto :eof
