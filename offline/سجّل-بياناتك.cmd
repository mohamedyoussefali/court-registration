@echo off
rem Court registration tool. Double-click it: the form opens, and the result file
rem is written in this same folder. Nothing to install, nothing to configure.
setlocal
cd /d "%~dp0"
set "COURT_SELF=%~f0"
where powershell >nul 2>nul
if errorlevel 1 goto nops
powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command "$ErrorActionPreference='Stop';$q=[char]34;try{$t=[IO.File]::ReadAllText($env:COURT_SELF,[Text.Encoding]::UTF8);$i=$t.LastIndexOf('#PAYLOAD#');if($i -lt 0){throw 'no-payload'};$h=$t.Substring($i+9).TrimStart();$base=$env:LOCALAPPDATA;if(-not $base){$base=$env:TEMP};$d=Join-Path $base 'court-tool';New-Item -ItemType Directory -Force -Path $d | Out-Null;$f=Join-Path $d 'tool.hta';[IO.File]::WriteAllText($f,$h,(New-Object Text.UTF8Encoding($true)));$env:COURT_OUT=(Get-Location).Path;$m=Join-Path $env:SystemRoot 'System32\mshta.exe';if(-not (Test-Path $m)){throw 'no-mshta'};$si=New-Object System.Diagnostics.ProcessStartInfo;$si.FileName=$m;$si.Arguments=$q+$f+$q;$si.UseShellExecute=$true;[void][System.Diagnostics.Process]::Start($si);Start-Sleep -Milliseconds 1500;if(-not (Get-Process mshta -ErrorAction SilentlyContinue)){throw 'no-window'}}catch{$e=$_.Exception.Message;if($e -eq 'no-mshta'){$b='2YXYtCDZhNin2YLZiiDYo9iv2KfYqSDZiNmK2YbYr9mI2LIg2KfZhNmE2Yog2KjYqti02LrZkdmEINin2YTYtdmB2K3YqSAobXNodGEpINi52YTZiSDYp9mE2KzZh9in2LIg2K/Zhy4NCg0K2KfZhNis2YfYp9iyINmF2K3Yqtin2Kwg2YbYs9iu2Kkg2YjZitmG2K/ZiNiyINmD2KfZhdmE2KnYjCDYo9mIINmB2YrZhyDYs9mK2KfYs9ipINi52YTZiSDYp9mE2KzZh9in2LIg2YXYp9mG2LnYqSDYp9mE2KrYtNi62YrZhC4NCtmD2YTZkdmFINmF2LPYpNmI2YQg2KfZhNmAIElUINmI2YLZiNmE2Yc6INmF2K3Yqtin2KwgbXNodGEg2YrYtNiq2LrZhC4='}elseif($e -eq 'no-window'){$b='2KfZhNij2K/Yp9ipINmF2YHYqtiq2K3Yqti0LiDYrNix2ZHYqCDYqtiv2YjYsyDYudmE2Ykg2KfZhNmF2YTZgSDYqtin2YbZii4NCg0K2YTZiCDZhtmB2LMg2KfZhNit2YPYp9mK2KnYjCDYp9io2LnYqiDYp9mE2LXZiNix2Kkg2K/ZiiDZhNmE2YXYs9ik2YjZhC4='}else{$b='2K3YtdmEINiu2LfYoyDZiNij2YbYpyDYqNmB2KrYrSDYp9mE2KPYr9in2KkuINis2LHZkdioINiq2K/ZiNizINi52YTZiSDYp9mE2YXZhNmBINiq2KfZhtmKLg0KDQrZhNmIINmG2YHYsyDYp9mE2K3Zg9in2YrYqdiMINin2KjYudiqINin2YTYtdmI2LHYqSDYr9mKINmE2YTZhdiz2KTZiNmELg=='};$s=New-Object -ComObject WScript.Shell;[void]$s.Popup([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b)),0,'Court tool',16)}"
exit /b
:nops
echo This tool needs Windows PowerShell, which is missing or blocked on this PC.
echo Ask the IT administrator to allow it, then run this file again.
pause
exit /b
#PAYLOAD#
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta http-equiv="X-UA-Compatible" content="IE=edge">
<title>تسجيل بيانات الموظف — وزارة العدل</title>
<hta:application
    id="app"
    applicationname="court-registration-tool"
    border="thin"
    caption="yes"
    maximizebutton="no"
    minimizebutton="yes"
    scroll="yes"
    singleinstance="yes"
    contextmenu="no" />
<script language="JScript" type="text/javascript">
// Any script error lands here as an Arabic line in the page instead of the English
// "Script Error" dialog. Returning true tells the host the error was handled.
window.onerror = function (msg, url, line) {
  try {
    var box = document.getElementById("msg");
    if (box) {
      box.style.color = "#8B2500";
      box.innerText = "حصل خطأ في الصفحة (سطر " + line + "). ابعت الصورة دي للمسؤول.";
    }
  } catch (e) {}
  return true;
};
</script>
<style>
  html,body{width:100%;overflow-x:hidden}
  body{background:#F7F4EC;color:#2b2b2b;font-family:Tahoma,"Segoe UI",sans-serif;font-size:14px;margin:0;padding:0}
  .band{height:12px;background:#AD8D42}
  .wrap{padding:14px 18px 24px;max-width:720px;margin:0 auto}
  .org{font-size:12px;color:#7a7466}
  h1{font-size:19px;margin:4px 0 12px;color:#2b2b2b}
  h2{font-size:14px;margin:0 0 8px;color:#4C5717}
  .card{background:#fff;border:1px solid #E6DCC4;padding:12px 14px;margin-bottom:12px}
  table.facts{width:100%;border-collapse:collapse;font-size:13px;table-layout:fixed}
  table.facts td{padding:3px 6px;border-bottom:1px dashed #E6DCC4}
  table.facts td.k{color:#7a7466;width:40%}
  table.facts td.v{font-family:Consolas,monospace;direction:ltr;text-align:left}
  label{font-size:13px;color:#7a7466;display:block;margin:8px 0 3px}
  select,input{font-family:Tahoma,sans-serif;font-size:14px;padding:6px 8px;border:1px solid #E6DCC4;background:#fff;width:100%;box-sizing:border-box;max-width:100%}
  input.ltr{direction:ltr;font-family:Consolas,monospace}
  table.people{width:100%;border-collapse:collapse;table-layout:fixed}
  table.people th{font-size:12px;color:#7a7466;font-weight:normal;text-align:right;padding:2px 4px}
  table.people td{padding:3px 4px}
  button{font-family:Tahoma,sans-serif;font-size:14px;padding:8px 16px;border:0;background:#AD8D42;color:#fff;cursor:pointer}
  button.ghost{background:#fff;color:#4C5717;border:1px solid #E6DCC4}
  button.del{background:#fff;color:#8B2500;border:1px solid #E6DCC4;padding:6px 10px}
  .actions{margin-top:12px}
  .msg{margin-top:10px;font-size:13px;line-height:1.7}
  .big{font-size:19px;font-weight:bold;line-height:1.9}
  .files{font-family:Consolas,monospace;font-size:12px;background:#F7F4EC;border:1px solid #E6DCC4;padding:8px;margin-top:8px}
  .files div{direction:ltr;unicode-bidi:isolate;text-align:left;margin:2px 0}
  .foot{text-align:center;font-size:11px;color:#7a7466;margin-top:14px}
  .hint{font-size:12px;color:#7a7466;line-height:1.6;margin:6px 0 0}
</style>
</head>
<body>
<div class="band"></div>
<div class="wrap">
  <div class="org">جمهورية مصر العربية — وزارة العدل — قطاع التفتيش القضائي</div>
  <h1>تسجيل بيانات الموظف</h1>

  <div class="card">
    <h2>البيانات اللي الأداة قرأتها من الجهاز</h2>
    <table class="facts">
      <tr><td class="k">الكمبيوتر</td><td class="v" id="fComputer">—</td></tr>
      <tr><td class="k">كارت الشبكة</td><td class="v" id="fAdapter">—</td></tr>
      <tr><td class="k">آي بي الجهاز</td><td class="v" id="fIp">—</td></tr>
      <tr><td class="k">بوابة الشبكة</td><td class="v" id="fGateway">—</td></tr>
      <tr><td class="k">MAC الكارت</td><td class="v" id="fMac">—</td></tr>
      <tr><td class="k">ترتيب المسار (metric)</td><td class="v" id="fMetric">—</td></tr>
      <tr><td class="k">ويندوز</td><td class="v" id="fWindows">—</td></tr>
    </table>
    <p class="hint">لو أي قيمة فاضية أو غلط، متكملش — كلّم المسؤول.</p>
    <p class="hint" id="factsWarn" style="color:#8B2500"></p>
  </div>

  <div class="card">
    <h2>بيانات الموظف</h2>
    <label for="entity">اسم المحكمة / الجهة</label>
    <input id="entity" type="text" maxlength="120" placeholder="اكتب اسم المحكمة أو الجهة بنفسك">

    <table class="people" id="peopleTable">
      <tr><th style="width:55%">اسم الموظف</th><th style="width:35%">رقم الواتساب</th><th></th></tr>
      <tr>
        <td><input type="text" id="pn0" maxlength="80" placeholder="الاسم كما هو في العمل"></td>
        <td><input type="text" class="ltr" id="pp0" maxlength="11" placeholder="01xxxxxxxxx"></td>
        <td></td>
      </tr>
    </table>
    <div class="actions">
      <button class="ghost" id="btnAdd">+ موظف آخر</button>
    </div>
    <p class="hint">كل موظف بيتحفظ له ملف لوحده جنب الأداة. لو الجهاز عليه أكتر من موظف، اضغط «+ موظف آخر» قبل الحفظ.</p>
  </div>

  <div class="actions">
    <button id="btnSave">حفظ</button>
  </div>
  <div class="msg" id="msg"></div>
  <div class="foot">جميع الحقوق محفوظة © وزارة العدل</div>
</div>



<script language="VBScript">
Dim gComputer, gAdapter, gIp, gGateway, gMac, gWindows, gFolder, gRowCount, gMetric

' The page is all VBScript, and an inline handler such as onload="Init()" would be parsed as
' JScript and fail with "Init is undefined". The events are bound here instead, by name.
Sub window_onload()
    On Error Resume Next
    Init
    If Err.Number <> 0 Then
        ShowMsg ("حصل خطأ وأنا بجهّز الأداة (" & Err.Description & "). اقفل الأداة وافتحها تاني، ولو حصل نفس الحكاية ابعت الصورة دي للمسؤول."), False
    End If
End Sub

Sub btnAdd_onclick()
    On Error Resume Next
    AddRow
    If Err.Number <> 0 Then ShowMsg ("مقدرتش أضيف صف جديد (" & Err.Description & ")."), False
End Sub

Sub btnSave_onclick()
    On Error Resume Next
    Save
    If Err.Number <> 0 Then ShowMsg ("حصل خطأ وأنا بحفظ الملف (" & Err.Description & "). مفيش ملف اتكتب — جرّب تاني، ولو حصل نفس الحكاية ابعت الصورة دي للمسؤول."), False
End Sub

' The × button of a row that was added later has no handler of its own (a handler written in
' the markup runs as JScript), so the click is caught once, here, for the whole page.
Sub document_onclick()
    Dim el
    On Error Resume Next
    Set el = window.event.srcElement
    If Err.Number <> 0 Then Exit Sub
    If Not el Is Nothing Then
        If LCase(CStr(el.className)) = "del" Then RemoveRow el
    End If
End Sub

Sub Init()
    window.resizeTo 780, 720
    gRowCount = 0
    ReadFacts
    On Error Resume Next
    document.getElementById("entity").focus
End Sub

' ------------------------------------------------------------------ network
Sub ReadFacts()
    Dim wmi, os, routes, r, adapters, a, bestIdx, bestMetric, bestGw, ip, desc, mac, pass, tried, k
    On Error Resume Next
    gComputer = CreateObject("WScript.Shell").ExpandEnvironmentStrings("%COMPUTERNAME%")
    gFolder = ToolFolder()
    Set wmi = GetObject("winmgmts:\\.\root\cimv2")

    Set os = wmi.ExecQuery("SELECT Caption, Version FROM Win32_OperatingSystem")
    For Each a In os
        gWindows = Trim(a.Caption & " " & a.Version)
    Next

    bestIdx = -1
    bestMetric = 999999
    Set routes = wmi.ExecQuery("SELECT InterfaceIndex, NextHop, Metric1 FROM Win32_IP4RouteTable WHERE Destination='0.0.0.0' AND Mask='0.0.0.0'")
    For Each r In routes
        If Not IsNull(r.NextHop) Then
            If r.NextHop <> "0.0.0.0" Then
                If CLng(r.Metric1) < bestMetric Then
                    bestMetric = CLng(r.Metric1)
                    bestIdx = CLng(r.InterfaceIndex)
                    bestGw = r.NextHop
                End If
            End If
        End If
    Next

    ' walk the default routes in metric order, skipping virtual adapters
    Set tried = CreateObject("Scripting.Dictionary")
    pass = 0
    Do While pass < 12 And bestIdx <> -1
        pass = pass + 1
        Set adapters = wmi.ExecQuery("SELECT InterfaceIndex, Description, MACAddress, IPAddress FROM Win32_NetworkAdapterConfiguration WHERE IPEnabled=True")
        ip = ""
        desc = ""
        mac = ""
        For Each a In adapters
            If CLng(a.InterfaceIndex) = bestIdx Then
                desc = a.Description
                mac = a.MACAddress
                If Not IsNull(a.IPAddress) Then
                    For k = 0 To UBound(a.IPAddress)
                        If InStr(a.IPAddress(k), ".") > 0 And Left(a.IPAddress(k), 8) <> "169.254." Then ip = a.IPAddress(k)
                    Next
                End If
            End If
        Next
        If ip <> "" Then
            If Not IsVirtual(desc) Then
                If Not IsVirtualIp(ip) Then Exit Do
            End If
        End If
        tried.Add (CStr(bestIdx)), True
        bestIdx = -1
        bestMetric = 999999
        For Each r In routes
            If Not IsNull(r.NextHop) Then
                If r.NextHop <> "0.0.0.0" Then
                    If Not tried.Exists(CStr(r.InterfaceIndex)) Then
                        If CLng(r.Metric1) < bestMetric Then
                            bestMetric = CLng(r.Metric1)
                            bestIdx = CLng(r.InterfaceIndex)
                            bestGw = r.NextHop
                        End If
                    End If
                End If
            End If
        Next
    Loop

    gIp = ip
    gGateway = bestGw
    If bestIdx = -1 Then
        gMetric = ""
    Else
        gMetric = bestMetric
    End If
    gAdapter = desc
    gMac = mac
    On Error GoTo 0

    document.getElementById("fComputer").innerText = gComputer
    document.getElementById("fAdapter").innerText = gAdapter
    document.getElementById("fIp").innerText = gIp
    document.getElementById("fGateway").innerText = gGateway
    document.getElementById("fMac").innerText = gMac
    document.getElementById("fWindows").innerText = gWindows
    document.getElementById("fMetric").innerText = gMetric

    Dim warn
    warn = ""
    If gIp = "" Then warn = "مش لاقي كارت شبكة متوصل (آي بي الجهاز فاضي). اتأكد إن الجهاز على الشبكة، وبعدين اقفل الأداة وافتحها تاني."
    If gGateway = "" And warn = "" Then warn = "مش لاقي بوابة الشبكة. اتأكد إن الجهاز على الشبكة."
    document.getElementById("factsWarn").innerText = warn
End Sub

Function IsVirtualIp(ip)
    Dim p, a, b, c
    IsVirtualIp = True
    If ip = "" Then Exit Function
    p = Split(ip, ".")
    If UBound(p) <> 3 Then Exit Function
    a = p(0)
    b = p(1)
    c = p(2)
    If a = "26" Or a = "127" Or a = "0" Then Exit Function
    If a = "169" And b = "254" Then Exit Function
    If a = "172" Then
        If CInt(b) >= 16 And CInt(b) <= 31 Then Exit Function
    End If
    If a = "192" And b = "168" And c = "56" Then Exit Function
    IsVirtualIp = False
End Function

Function IsVirtual(desc)
    Dim d
    d = LCase(desc & "")
    IsVirtual = False
    If InStr(d, "hyper-v") > 0 Or InStr(d, "vethernet") > 0 Or InStr(d, "wsl") > 0 _
       Or InStr(d, "radmin") > 0 Or InStr(d, "vmware") > 0 Or InStr(d, "virtualbox") > 0 _
       Or InStr(d, "tap-") > 0 Or InStr(d, "openvpn") > 0 Or InStr(d, "wireguard") > 0 _
       Or InStr(d, "loopback") > 0 Or InStr(d, "hamachi") > 0 Or InStr(d, "tailscale") > 0 _
       Or InStr(d, "zerotier") > 0 Or InStr(d, "vpn") > 0 Then IsVirtual = True
End Function

' Where the result file goes.
' Started from the .cmd, the page itself sits in a temp folder, so the folder the employee
' double-clicked arrives in COURT_OUT. Run as a plain .hta it is the folder holding the .hta.
Function ToolFolder()
    Dim p, outFolder, shell
    On Error Resume Next
    Set shell = CreateObject("WScript.Shell")
    outFolder = shell.Environment("PROCESS")("COURT_OUT")
    If Err.Number = 0 Then
        If Len(outFolder) > 0 Then
            If CreateObject("Scripting.FileSystemObject").FolderExists(outFolder) Then
                ToolFolder = outFolder
                Exit Function
            End If
        End If
    End If
    Err.Clear
    On Error GoTo 0
    p = Unescape(document.location.pathname)
    p = Replace(p, "/", "\")
    If Left(p, 1) = "\" Then p = Mid(p, 2)
    outFolder = CreateObject("Scripting.FileSystemObject").GetParentFolderName(p)
    ' Opened from inside a zip, Windows runs the file from a temp folder: the result would be
    ' lost there, so it goes to the Desktop instead, and the message shows the real folder.
    If IsTempFolder(outFolder) Then
        On Error Resume Next
        Dim desk
        desk = CreateObject("WScript.Shell").SpecialFolders("Desktop")
        If Err.Number = 0 Then
            If Len(desk) > 0 Then outFolder = desk
        End If
        Err.Clear
        On Error GoTo 0
    End If
    ToolFolder = outFolder
End Function

Function IsTempFolder(folder)
    Dim low
    low = LCase(folder & "")
    IsTempFolder = (InStr(low, "\appdata\local\temp") > 0) _
        Or (InStr(low, "\temp\") > 0) _
        Or (Right(low, 5) = "\temp")
End Function

' ------------------------------------------------------------------ the form
Sub AddRow()
    Dim tbl, row, c1, c2, c3, n, p, b
    Set tbl = document.getElementById("peopleTable")
    gRowCount = gRowCount + 1
    Set row = tbl.insertRow(-1)
    Set c1 = row.insertCell(-1)
    Set c2 = row.insertCell(-1)
    Set c3 = row.insertCell(-1)
    c1.innerHTML = "<input type=""text"" id=""pn" & gRowCount & """ maxlength=""80"" placeholder=""الاسم كما هو في العمل"">"
    c2.innerHTML = "<input type=""text"" class=""ltr"" id=""pp" & gRowCount & """ maxlength=""11"" placeholder=""01xxxxxxxxx"">"
    c3.innerHTML = "<button type=""button"" class=""del"">×</button>"
End Sub

Sub RemoveRow(btn)
    Dim tbl, row
    On Error Resume Next
    Set tbl = document.getElementById("peopleTable")
    Set row = btn.parentNode.parentNode
    If Err.Number <> 0 Then Exit Sub
    If row Is Nothing Then Exit Sub
    If tbl.rows.length > 2 Then tbl.deleteRow row.rowIndex
End Sub

Function Pad2(v)
    Pad2 = Right("0" & CStr(v), 2)
End Function

Function Stamp()
    Dim d
    d = Now
    Stamp = Year(d) & Pad2(Month(d)) & Pad2(Day(d)) & "-" & Pad2(Hour(d)) & Pad2(Minute(d))
End Function

Function IsoNow()
    Dim d, bias, sign, hh, mm
    d = Now
    bias = 120
    On Error Resume Next
    bias = CLng(CreateObject("WScript.Shell").RegRead("HKEY_LOCAL_MACHINE\SYSTEM\CurrentControlSet\Control\TimeZoneInformation\ActiveTimeBias"))
    If Err.Number <> 0 Then
        Err.Clear
        bias = CLng(CreateObject("WScript.Shell").RegRead("HKEY_LOCAL_MACHINE\SYSTEM\CurrentControlSet\Control\TimeZoneInformation\Bias"))
    End If
    If Err.Number <> 0 Then bias = 120
    On Error GoTo 0
    ' ActiveTimeBias is UTC = local + bias, so the local offset is minus that
    Dim offset
    offset = -bias
    sign = "+"
    If offset < 0 Then sign = "-" : offset = -offset
    hh = Int(offset / 60)
    mm = offset Mod 60
    IsoNow = Year(d) & "-" & Pad2(Month(d)) & "-" & Pad2(Day(d)) & "T" & Pad2(Hour(d)) & ":" & _
             Pad2(Minute(d)) & ":" & Pad2(Second(d)) & sign & Pad2(hh) & ":" & Pad2(mm)
End Function

Sub Save()
    Dim court, tbl, i, row, name, phone, made, fso, file, lines, path
    Dim courtSlug, compSlug, empSlug, stampText, folderObj, f, pattern, msgLines, lastPath
    court = Trim(document.getElementById("entity").value)
    If Len(court) < 3 Then
        ShowMsg ("اكتب اسم المحكمة أو الجهة الأول."), False
        document.getElementById("entity").focus
        Exit Sub
    End If
    If gIp = "" Then
        ShowMsg ("آي بي الجهاز فاضي — اتأكد إن الجهاز متوصل بالشبكة، أو كلّم المسؤول."), False
        Exit Sub
    End If

    Set tbl = document.getElementById("peopleTable")
    For i = 1 To tbl.rows.length - 1
        Set row = tbl.rows(i)
        name = Trim(row.cells(0).getElementsByTagName("input")(0).value)
        phone = Trim(row.cells(1).getElementsByTagName("input")(0).value)
        If Len(name) < 2 Then
            ShowMsg ("صف " & i & ": اكتب اسم الموظف."), False
            Exit Sub
        End If
        If Len(phone) <> 11 Or Left(phone, 2) <> "01" Then
            ShowMsg ("صف " & i & ": رقم الواتساب لازم 11 رقم ويبدأ بـ 01."), False
            Exit Sub
        End If
    Next

    Set fso = CreateObject("Scripting.FileSystemObject")
    Set folderObj = fso.GetFolder(gFolder)
    Set tbl = document.getElementById("peopleTable")
    courtSlug = SafeName(court)
    If courtSlug = "" Then courtSlug = "court"
    compSlug = SafeName(gComputer)
    If compSlug = "" Then compSlug = "PC"
    stampText = Stamp()
    made = 0
    msgLines = ""

    For i = 1 To tbl.rows.length - 1
        Set row = tbl.rows(i)
        name = Trim(row.cells(0).getElementsByTagName("input")(0).value)
        phone = Trim(row.cells(1).getElementsByTagName("input")(0).value)
        empSlug = SafeName(name)
        If empSlug = "" Then empSlug = "employee-" & i

        ' A second run for the same employee on the same machine replaces the earlier file
        ' instead of leaving a near-duplicate that looks identical.
        pattern = courtSlug & "__" & compSlug & "__" & empSlug & "__*.txt"
        ' collect first, delete after: deleting inside a For Each over the folder skips files
        Dim oldFiles, oldCount
        oldFiles = ""
        oldCount = 0
        On Error Resume Next
        For Each f In folderObj.Files
            If LCase(f.Name) Like LCase(pattern) Then
                oldFiles = oldFiles & f.Name & vbLf
                oldCount = oldCount + 1
            End If
        Next
        If oldCount > 0 Then
            Dim oldList, j
            oldList = Split(oldFiles, vbLf)
            For j = 0 To UBound(oldList)
                If Len(oldList(j)) > 0 Then
                    On Error Resume Next
                    fso.DeleteFile (gFolder & "\" & oldList(j)), True
                    Err.Clear
                End If
            Next
        End If
        On Error GoTo 0

        lines = ""
        lines = lines & "المحكمة = " & court & vbCrLf
        lines = lines & "الكمبيوتر = " & gComputer & vbCrLf
        lines = lines & "الموظف = " & name & vbCrLf
        lines = lines & "الواتساب = " & phone & vbCrLf
        lines = lines & "آي بي الجهاز = " & gIp & vbCrLf
        lines = lines & "بوابة الشبكة = " & gGateway & vbCrLf
        lines = lines & "الكارت = " & gAdapter & vbCrLf
        lines = lines & "MAC الكارت = " & gMac & vbCrLf
        lines = lines & "ويندوز = " & gWindows & vbCrLf
        lines = lines & "وقت القراءة = " & IsoNow() & vbCrLf
        lines = lines & "نسخة الأداة = 1" & vbCrLf

        path = gFolder & "\" & courtSlug & "__" & compSlug & "__" & empSlug & "__" & stampText & ".txt"
        Set file = fso.CreateTextFile(path, True, True)
        file.Write lines
        file.Close
        made = made + 1
        lastPath = path
        msgLines = msgLines & "<div>" & ShowName(fso.GetFileName(path)) & "</div>"
    Next

    ShowBig made, msgLines
    On Error Resume Next
    CreateObject("WScript.Shell").Run "explorer.exe /select,""" & lastPath & """", 1, False
    On Error GoTo 0
End Sub

' The name mixes Arabic and Latin, so the browser engine reorders it on screen.
' Each segment is wrapped in an isolate (plus a left-to-right mark for older engines)
' so what is displayed matches the real name on disk.
Function ShowName(n)
    Dim parts, i, out
    parts = Split(n, "__")
    out = ""
    For i = 0 To UBound(parts)
        If i > 0 Then out = out & "__"
        out = out & ChrW(8294) & parts(i) & ChrW(8295) & ChrW(8206)
    Next
    ShowName = out
End Function

Sub ShowBig(count, fileList)
    Dim box
    Set box = document.getElementById("msg")
    box.className = "msg"
    box.innerHTML = "<div class=""big"" style=""color:#4C5717"">تم إنشاء ملف، أرسله إلى الواتساب على رقم 01550222550</div>" & _
        "<div class=""big"" style=""color:#8B2500"">كـ «مستند»، مش صورة</div>" & _
        "<div style=""margin-top:8px"">عدد الملفات: " & count & " — في الفولدر ده:</div>" & _
        "<div class=""files""><div>" & ShowName(gFolder) & "</div>" & fileList & "</div>" & _
        "<div style=""margin-top:6px"">فتحت الفولدر وحددت الملف. لو فيه أكتر من ملف، ابعتهم كلهم مرة واحدة على نفس الرقم.</div>"
End Sub

Function SafeName(v)
    Dim i, c, out, code
    out = ""
    For i = 1 To Len(v)
        c = Mid(v, i, 1)
        code = AscW(c)
        If code < 0 Then code = code + 65536
        If c = " " Or c = "-" Or c = "_" Then
            out = out & "-"
        ElseIf c = "\" Or c = "/" Or c = ":" Or c = "*" Or c = "?" Or c = """" Or c = "<" Or c = ">" Or c = "|" Then
            ' characters Windows does not allow in a file name are dropped
        ElseIf (code >= 48 And code <= 57) Or (code >= 65 And code <= 90) Or (code >= 97 And code <= 122) Then
            out = out & c
        ElseIf code >= 1568 And code <= 1610 Then
            out = out & c        ' Arabic letters
        ElseIf code = 1569 Or code = 1570 Or code = 1571 Or code = 1572 Or code = 1573 Or code = 1574 Or code = 1575 Then
            out = out & c
        ElseIf code = 1600 Or code = 1601 Or code = 1602 Or code = 1603 Or code = 1604 Or code = 1605 Then
            out = out & c
        ElseIf code = 1606 Or code = 1607 Or code = 1608 Or code = 1609 Then
            out = out & c
        End If
    Next
    Do While InStr(out, "--") > 0
        out = Replace(out, "--", "-")
    Loop
    out = Trim(out)
    Do While Left(out, 1) = "-"
        out = Mid(out, 2)
    Loop
    Do While Right(out, 1) = "-"
        out = Left(out, Len(out) - 1)
    Loop
    If Len(out) > 40 Then out = Left(out, 40)
    SafeName = out
End Function

Sub ShowMsg(text, ok)
    Dim m
    Set m = document.getElementById("msg")
    m.innerText = text
    If ok Then
        m.style.color = "#4C5717"
    Else
        m.style.color = "#8B2500"
    End If
End Sub
</script>
</body>
</html>
