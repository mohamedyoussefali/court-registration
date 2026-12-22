#!/usr/bin/env python3
"""Builds the .cmd fallback: one file, and its contents are not readable text.

The page is deflated and then base64-encoded, so opening the file in Notepad shows one long block
of meaningless characters instead of the form, the validation and the file format. The launcher
inflates it in memory with .NET, writes the page to %LOCALAPPDATA%\\court-tool and opens it with
mshta, handing it the folder the .cmd sits in.

This is obfuscation, not encryption: the key is inside the file, so anyone who knows what they are
doing can get the page back. The .exe is the build that does not expose the page at all.

Nothing here runs on Linux: the .cmd is only checked for shape.
"""
import base64
import io
import os
import sys
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OFFLINE = os.path.dirname(HERE)
HTA = os.path.join(OFFLINE, 'سجّل-بياناتك.hta')
OUT = os.path.join(OFFLINE, 'سجّل-بياناتك.cmd')
MARK = '#PAYLOAD#'

NO_MSHTA = ('مش لاقي أداة ويندوز اللي بتشغّل الصفحة (mshta) على الجهاز ده.\r\n\r\n'
            'الجهاز محتاج نسخة ويندوز كاملة، أو فيه سياسة على الجهاز مانعة التشغيل.\r\n'
            'كلّم مسؤول الـ IT وقوله: محتاج mshta يشتغل.')
NO_WINDOW = ('الأداة مفتتحتش. جرّب تدوس على الملف تاني.\r\n\r\n'
             'لو نفس الحكاية، ابعت الصورة دي للمسؤول.')
ANY_ERROR = ('حصل خطأ وأنا بفتح الأداة. جرّب تدوس على الملف تاني.\r\n\r\n'
             'لو نفس الحكاية، ابعت الصورة دي للمسؤول.')


def b64(text):
    return base64.b64encode(text.encode('utf-8')).decode('ascii')


def build():
    html = io.open(HTA, encoding='utf-8-sig').read()
    raw = html.encode('utf-8')
    packed = zlib.compress(raw, 9)[2:-4]          # raw deflate, no zlib header
    payload = base64.b64encode(packed).decode('ascii')
    if MARK in payload:
        sys.exit('the payload contains the marker')

    ps = (
        "$ErrorActionPreference='Stop';$q=[char]34;"
        "try{"
        "$t=[IO.File]::ReadAllText($env:COURT_SELF,[Text.Encoding]::UTF8);"
        "$i=$t.LastIndexOf('" + MARK + "');"
        "if($i -lt 0){throw 'no-payload'};"
        "$b=($t.Substring($i+" + str(len(MARK)) + ") -replace '\\s','');"
        "$ms=New-Object IO.MemoryStream(,[Convert]::FromBase64String($b));"
        "$ds=New-Object IO.Compression.DeflateStream($ms,[IO.Compression.CompressionMode]::Decompress);"
        "$sr=New-Object IO.StreamReader($ds,[Text.Encoding]::UTF8);"
        "$h=$sr.ReadToEnd();"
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
        "if($e -eq 'no-mshta'){$x='" + b64(NO_MSHTA) + "'}"
        "elseif($e -eq 'no-window'){$x='" + b64(NO_WINDOW) + "'}"
        "else{$x='" + b64(ANY_ERROR) + "'};"
        "$s=New-Object -ComObject WScript.Shell;"
        "[void]$s.Popup([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($x)),0,'Court tool',16)"
        "}"
    )

    header = (
        '@echo off\r\n'
        'rem Court registration tool. Double-click it: the form opens, and the result file\r\n'
        'rem is written in this same folder.\r\n'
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

    lines = [payload[i:i + 180] for i in range(0, len(payload), 180)]
    body = header + '\r\n'.join(lines) + '\r\n'
    io.open(OUT, 'w', encoding='utf-8', newline='').write(body)
    return OUT, len(body.encode('utf-8')), len(raw), len(packed)


if __name__ == '__main__':
    path, total, raw, packed = build()
    print('wrote %s' % path)
    print('page %d bytes -> packed %d -> file %d bytes' % (raw, packed, total))
