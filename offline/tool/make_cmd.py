#!/usr/bin/env python3
"""Builds the one file the employee gets: سجّل-بياناتك.cmd

The file carries the whole form inside itself. Double-clicking it runs a hidden PowerShell that
writes the page to %LOCALAPPDATA%\\court-tool\\tool.hta, hands it the folder the .cmd sits in
(COURT_OUT) and opens it with mshta. The result .txt is written next to the .cmd, not in the temp
folder, and the black window closes by itself.

Nothing here runs on Linux: the .cmd is only checked for shape. Windows behaviour is unverified.
"""
import io
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OFFLINE = os.path.dirname(HERE)
HTA = os.path.join(OFFLINE, 'سجّل-بياناتك.hta')
OUT = os.path.join(OFFLINE, 'سجّل-بياناتك.cmd')
MARK = '#PAYLOAD#'

# The three things that can go wrong before the form is on screen. Kept as base64 so the batch
# file itself stays pure ASCII: cmd reads its own file in the console code page, and Arabic in it
# would arrive mangled.
NO_MSHTA = ('مش لاقي أداة ويندوز اللي بتشغّل الصفحة (mshta) على الجهاز ده.\r\n\r\n'
            'الجهاز محتاج نسخة ويندوز كاملة، أو فيه سياسة على الجهاز مانعة التشغيل.\r\n'
            'كلّم مسؤول الـ IT وقوله: محتاج mshta يشتغل.')
NO_WINDOW = ('الأداة مفتتحتش. جرّب تدوس على الملف تاني.\r\n\r\n'
             'لو نفس الحكاية، ابعت الصورة دي للمسؤول.')
ANY_ERROR = ('حصل خطأ وأنا بفتح الأداة. جرّب تدوس على الملف تاني.\r\n\r\n'
             'لو نفس الحكاية، ابعت الصورة دي للمسؤول.')


def b64(text):
    import base64
    return base64.b64encode(text.encode('utf-8')).decode('ascii')


def build():
    html = io.open(HTA, encoding='utf-8-sig').read()
    if MARK in html:
        sys.exit('the page itself contains the payload marker')
    payload = html.replace('\r\n', '\n')
    payload = payload.replace('\n', '\r\n')
    if not payload.endswith('\r\n'):
        payload += '\r\n'

    ps = (
        "$ErrorActionPreference='Stop';$q=[char]34;"
        "try{"
        "$t=[IO.File]::ReadAllText($env:COURT_SELF,[Text.Encoding]::UTF8);"
        "$i=$t.LastIndexOf('" + MARK + "');"
        "if($i -lt 0){throw 'no-payload'};"
        "$h=$t.Substring($i+" + str(len(MARK)) + ").TrimStart();"
        "$base=$env:LOCALAPPDATA;if(-not $base){$base=$env:TEMP};$d=Join-Path $base 'court-tool';"
        "New-Item -ItemType Directory -Force -Path $d | Out-Null;"
        "$f=Join-Path $d 'tool.hta';"
        "[IO.File]::WriteAllText($f,$h,(New-Object Text.UTF8Encoding($true)));"
        "$env:COURT_OUT=(Get-Location).Path;"
        "$m=Join-Path $env:SystemRoot 'System32\\mshta.exe';"
        "if(-not (Test-Path $m)){throw 'no-mshta'};"
        "$si=New-Object System.Diagnostics.ProcessStartInfo;"
        "$si.FileName=$m;$si.Arguments=$q+$f+$q;$si.UseShellExecute=$true;"
        "[void][System.Diagnostics.Process]::Start($si);"
        "Start-Sleep -Milliseconds 1500;"
        "if(-not (Get-Process mshta -ErrorAction SilentlyContinue)){throw 'no-window'}"
        "}catch{"
        "$e=$_.Exception.Message;"
        "if($e -eq 'no-mshta'){$b='" + b64(NO_MSHTA) + "'}"
        "elseif($e -eq 'no-window'){$b='" + b64(NO_WINDOW) + "'}"
        "else{$b='" + b64(ANY_ERROR) + "'};"
        "$s=New-Object -ComObject WScript.Shell;"
        "[void]$s.Popup([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b)),0,'Court tool',16)"
        "}"
    )

    header = (
        '@echo off\r\n'
        'rem Court registration tool. Double-click it: the form opens, and the result file\r\n'
        'rem is written in this same folder. Nothing to install, nothing to configure.\r\n'
        'setlocal\r\n'
        'cd /d "%~dp0"\r\n'
        'set "COURT_SELF=%~f0"\r\n'
        'where powershell >nul 2>nul\r\n'
        'if errorlevel 1 goto nops\r\n'
        'powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command "' + ps + '"\r\n'
        'exit /b\r\n'
        ':nops\r\n'
        'echo This tool needs Windows PowerShell, which is missing or blocked on this PC.\r\n'
        'echo Ask the IT administrator to allow it, then run this file again.\r\n'
        'pause\r\n'
        'exit /b\r\n'
        + MARK + '\r\n'
    )

    body = header + payload
    io.open(OUT, 'w', encoding='utf-8', newline='').write(body)
    return OUT, len(body.encode('utf-8')), len(payload.encode('utf-8'))


if __name__ == '__main__':
    path, total, pay = build()
    print('wrote %s' % path)
    print('total %d bytes, payload %d bytes' % (total, pay))
