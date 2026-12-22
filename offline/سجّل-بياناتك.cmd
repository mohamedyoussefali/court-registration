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
<script type="text/javascript">
// A script error shows as an Arabic line in the page instead of the English "Script Error"
// dialog. Returning true tells the host the error was handled.
window.onerror = function (msg, url, line) {
  try {
    showError("حصل خطأ في الصفحة (سطر " + line + "): " + msg);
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
  table.facts td.v{font-family:Consolas,monospace;direction:ltr;text-align:left;word-break:break-all}
  label{font-size:13px;color:#7a7466;display:block;margin:8px 0 3px}
  select,input{font-family:Tahoma,sans-serif;font-size:14px;padding:6px 8px;border:1px solid #E6DCC4;background:#fff;width:100%;box-sizing:border-box;max-width:100%}
  input.ltr{direction:ltr;font-family:Consolas,monospace}
  table.people{width:100%;border-collapse:collapse;table-layout:fixed}
  table.people th{font-size:12px;color:#7a7466;font-weight:normal;text-align:right;padding:2px 4px}
  table.people td{padding:3px 4px}
  button{font-family:Tahoma,sans-serif;font-size:14px;padding:8px 16px;border:0;background:#AD8D42;color:#fff;cursor:pointer}
  button.ghost{background:#fff;color:#4C5717;border:1px solid #E6DCC4}
  button.del{background:#fff;color:#8B2500;border:1px solid #E6DCC4;padding:6px 10px}
  button[disabled]{opacity:.55;cursor:default}
  .actions{margin-top:12px}
  .msg{margin-top:10px;font-size:13px;line-height:1.7}
  .big{font-size:19px;font-weight:bold;line-height:1.9}
  .files{font-family:Consolas,monospace;font-size:12px;background:#F7F4EC;border:1px solid #E6DCC4;padding:8px;margin-top:8px}
  .files div{direction:ltr;unicode-bidi:isolate;text-align:left;margin:2px 0}
  .foot{text-align:center;font-size:11px;color:#7a7466;margin-top:14px}
  .hint{font-size:12px;color:#7a7466;line-height:1.6;margin:6px 0 0}
  .warn{background:#FDF3F1;border:1px solid #E4B4A8;color:#8B2500;padding:8px 10px;margin-top:8px;font-size:13px;line-height:1.7;display:none}
  .diag{font-family:Consolas,monospace;font-size:11.5px;direction:ltr;text-align:left;background:#F7F4EC;border:1px solid #E6DCC4;padding:8px;margin-top:8px;white-space:pre-wrap;display:none;max-height:220px;overflow:auto}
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
      <tr><td class="k">مصدر القراءة</td><td class="v" id="fSource">—</td></tr>
    </table>
    <div class="warn" id="warnBox"></div>
    <div class="diag" id="diagBox"></div>
    <div class="actions">
      <button type="button" class="ghost" id="btnDiag" style="font-size:12px;padding:6px 12px">تشخيص</button>
      <button type="button" class="ghost" id="btnRetry" style="font-size:12px;padding:6px 12px">إعادة قراءة الجهاز</button>
    </div>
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
      <button type="button" class="ghost" id="btnAdd">+ موظف آخر</button>
    </div>
    <p class="hint">كل موظف بيتحفظ له ملف لوحده جنب الأداة. لو الجهاز عليه أكتر من موظف، اضغط «+ موظف آخر» قبل الحفظ.</p>
  </div>

  <div class="actions">
    <button type="button" id="btnSave">حفظ</button>
  </div>
  <div class="msg" id="msg"></div>
  <div class="foot">جميع الحقوق محفوظة © وزارة العدل</div>
</div>

<script type="text/javascript">
// ------------------------------------------------------------------ state
var g = {
  computer: "", adapter: "", ip: "", gateway: "", mac: "", windows: "", metric: "",
  folder: "", source: "", notes: [], diag: [], warnings: []
};
var gRowCount = 0;

function $(id) { return document.getElementById(id); }

function trim(v) { return (v === null || v === undefined) ? "" : String(v).replace(/^\s+|\s+$/g, ""); }

function pad2(v) { return (v < 10 ? "0" : "") + v; }

function stamp() {
  var d = new Date();
  return d.getFullYear() + pad2(d.getMonth() + 1) + pad2(d.getDate()) + "-" + pad2(d.getHours()) + pad2(d.getMinutes());
}

// Local time with the machine's own offset, the same shape the server reads.
function isoNow() {
  var d = new Date();
  var off = -d.getTimezoneOffset();
  var sign = off < 0 ? "-" : "+";
  if (off < 0) off = -off;
  return d.getFullYear() + "-" + pad2(d.getMonth() + 1) + "-" + pad2(d.getDate()) + "T" +
    pad2(d.getHours()) + ":" + pad2(d.getMinutes()) + ":" + pad2(d.getSeconds()) +
    sign + pad2(Math.floor(off / 60)) + ":" + pad2(off % 60);
}

// A file name Windows accepts, keeping Arabic letters and Latin/digits.
function safeName(v) {
  var out = "", i, c, code;
  v = String(v === null || v === undefined ? "" : v);
  for (i = 0; i < v.length; i++) {
    c = v.charAt(i);
    code = v.charCodeAt(i);
    if (c === " " || c === "-" || c === "_") { out += "-"; continue; }
    if (code >= 0x0600 && code <= 0x06FF) { out += c; continue; }
    if ((code >= 48 && code <= 57) || (code >= 65 && code <= 90) || (code >= 97 && code <= 122)) { out += c; continue; }
  }
  while (out.indexOf("--") >= 0) out = out.replace("--", "-");
  while (out.charAt(0) === "-") out = out.substring(1);
  while (out.charAt(out.length - 1) === "-") out = out.substring(0, out.length - 1);
  if (out.length > 40) out = out.substring(0, 40);
  return out;
}

function shell() { return new ActiveXObject("WScript.Shell"); }
function fs() { return new ActiveXObject("Scripting.FileSystemObject"); }

function note(step, message) {
  g.notes.push(step + ": " + message);
}

// ------------------------------------------------------------------ where the file goes
function toolFolder() {
  var out = "", p, f;
  try {
    out = shell().Environment("PROCESS")("COURT_OUT");
  } catch (e) { out = ""; }
  out = trim(out);
  try {
    if (out && fs().FolderExists(out)) return out;
  } catch (e) {}
  try {
    p = unescape(document.location.pathname).replace(/\//g, "\\");
    if (p.charAt(0) === "\\") p = p.substring(1);
    f = fs().GetParentFolderName(p);
    if (f && isTempFolder(f)) {
      try {
        var desk = shell().SpecialFolders("Desktop");
        if (desk) return desk;
      } catch (e) {}
    }
    return f;
  } catch (e) {
    note("فولدر الحفظ", e.message);
    return "";
  }
}

function isTempFolder(folder) {
  var low = String(folder).toLowerCase();
  return low.indexOf("\\appdata\\local\\temp") >= 0 || low.indexOf("\\temp\\") >= 0 || low.substring(low.length - 5) === "\\temp";
}

// ------------------------------------------------------------------ reading the machine
function isVirtual(desc) {
  var d = String(desc || "").toLowerCase();
  var words = ["hyper-v", "vethernet", "wsl", "radmin", "vmware", "virtualbox", "tap-", "openvpn",
    "wireguard", "loopback", "hamachi", "tailscale", "zerotier", "vpn", "bluetooth", "pseudo"];
  for (var i = 0; i < words.length; i++) if (d.indexOf(words[i]) >= 0) return true;
  return false;
}

function isVirtualIp(ip) {
  var p = String(ip || "").split(".");
  if (p.length !== 4) return true;
  var a = p[0], b = p[1], c = p[2];
  if (a === "26" || a === "127" || a === "0") return true;
  if (a === "169" && b === "254") return true;
  if (a === "172" && Number(b) >= 16 && Number(b) <= 31) return true;
  if (a === "192" && b === "168" && c === "56") return true;
  return false;
}

// WMI hands back a VBArray, not a JavaScript array.
function toArray(v) {
  if (!v) return [];
  try { if (typeof v.length === "number") return v; } catch (e) {}
  try { return (new VBArray(v)).toArray(); } catch (e) { return []; }
}

function firstIp(list) {
  var arr = toArray(list);
  for (var i = 0; i < arr.length; i++) {
    var ip = String(arr[i]);
    if (ip.indexOf(".") > 0 && ip.substring(0, 8) !== "169.254.") return ip;
  }
  return "";
}

// WMI first: it gives the route table, the adapter behind it and the address in one place.
function readFromWmi() {
  var wmi, got = false, i;
  try {
    wmi = GetObject("winmgmts:\\\\.\\root\\cimv2");
  } catch (e) {
    note("WMI", "مش قادر أفتح WMI (" + e.message + ")");
    return false;
  }
  try {
    var os = new Enumerator(wmi.ExecQuery("SELECT Caption, Version FROM Win32_OperatingSystem"));
    for (; !os.atEnd(); os.moveNext()) {
      var o = os.item();
      g.windows = trim(o.Caption + " " + o.Version);
    }
  } catch (e) { note("WMI ويندوز", e.message); }

  var routes = [];
  try {
    var rs = new Enumerator(wmi.ExecQuery("SELECT InterfaceIndex, NextHop, Metric1 FROM Win32_IP4RouteTable WHERE Destination='0.0.0.0' AND Mask='0.0.0.0'"));
    for (; !rs.atEnd(); rs.moveNext()) {
      var r = rs.item();
      if (r.NextHop && String(r.NextHop) !== "0.0.0.0") {
        routes.push({ index: Number(r.InterfaceIndex), metric: Number(r.Metric1), gateway: String(r.NextHop) });
      }
    }
  } catch (e) { note("WMI المسارات", e.message); }

  routes.sort(function (a, b) { return a.metric - b.metric; });

  var adapters = [];
  try {
    var as = new Enumerator(wmi.ExecQuery("SELECT InterfaceIndex, Description, MACAddress, IPAddress FROM Win32_NetworkAdapterConfiguration WHERE IPEnabled=True"));
    for (; !as.atEnd(); as.moveNext()) {
      var a = as.item();
      adapters.push({
        index: Number(a.InterfaceIndex),
        desc: trim(a.Description),
        mac: trim(a.MACAddress),
        ip: firstIp(a.IPAddress)
      });
    }
  } catch (e) { note("WMI الكروت", e.message); }

  for (i = 0; i < adapters.length; i++) {
    g.diag.push("[WMI] index=" + adapters[i].index + " ip=" + (adapters[i].ip || "-") +
      " mac=" + (adapters[i].mac || "-") + " name=" + adapters[i].desc);
  }

  for (i = 0; i < routes.length && i < 12; i++) {
    var route = routes[i];
    var found = null;
    for (var j = 0; j < adapters.length; j++) if (adapters[j].index === route.index) found = adapters[j];
    if (!found) continue;
    g.diag.push("[WMI] route metric=" + route.metric + " gw=" + route.gateway + " index=" + route.index +
      " -> " + (isVirtual(found.desc) ? "متخطي (كارت وهمي)" : "مرشح") + " ip=" + (found.ip || "-"));
    if (isVirtual(found.desc) || !found.ip || isVirtualIp(found.ip)) continue;
    g.adapter = found.desc;
    g.mac = found.mac;
    g.ip = found.ip;
    g.gateway = route.gateway;
    g.metric = String(route.metric);
    g.source = "WMI";
    got = true;
    break;
  }
  if (!got) note("WMI", "مالقيتش كارت شبكة حقيقي في المسارات الافتراضية");
  return got;
}

function runCommand(command) {
  try {
    var ex = new ActiveXObject("WScript.Shell").Exec(command);
    var out = ex.StdOut.ReadAll();
    try { ex.Terminate(); } catch (e) {}
    return out;
  } catch (e) {
    note("تنفيذ " + command, e.message);
    return "";
  }
}

// route print -4 is a table of numbers, so it reads the same on an Arabic or an English Windows:
// destination, netmask, gateway, interface address, metric.
function readFromCommands() {
  var out = runCommand("cmd /c route print -4");
  var lines = String(out).split(/\r?\n/);
  var routes = [], i;
  for (i = 0; i < lines.length; i++) {
    var m = lines[i].match(/^\s*0\.0\.0\.0\s+0\.0\.0\.0\s+(\d{1,3}(?:\.\d{1,3}){3})\s+(\d{1,3}(?:\.\d{1,3}){3})\s+(\d+)/);
    if (m) routes.push({ gateway: m[1], ip: m[2], metric: Number(m[3]) });
  }
  if (!routes.length) {
    note("route print", "مالقيتش مسار افتراضي 0.0.0.0 في مخرج route print");
    return false;
  }
  routes.sort(function (a, b) { return a.metric - b.metric; });
  var best = null;
  for (i = 0; i < routes.length; i++) {
    g.diag.push("[route] default gw=" + routes[i].gateway + " ip=" + routes[i].ip + " metric=" + routes[i].metric +
      (isVirtualIp(routes[i].ip) ? "  (كارت وهمي، متخطي)" : ""));
    if (isVirtualIp(routes[i].ip)) continue;
    best = routes[i];
    break;
  }
  if (!best) {
    note("route print", "كل المسارات الافتراضية على كروت وهمية");
    return false;
  }
  g.ip = best.ip;
  g.gateway = best.gateway;
  g.metric = String(best.metric);
  g.source = "route + ipconfig";

  var cfg = readFromIpconfig(best.ip);
  if (!cfg) {
    note("ipconfig", "مالقيتش بلوك الكارت اللي عليه العنوان " + best.ip);
  } else {
    g.adapter = cfg.title;
    g.mac = cfg.mac;
  }
  if (!g.mac) {
    g.mac = macFromGetmac(g.adapter);
    if (g.mac) g.source += " + getmac";
  }
  return true;
}

// The block that carries that address. An adapter header is a line ending in ":" followed by a
// line of dashes, which is the same on every Windows language.
function readFromIpconfig(ip) {
  var out = runCommand("cmd /c ipconfig /all");
  var lines = String(out).split(/\r?\n/);
  var sections = [], cur = null, i;
  for (i = 0; i < lines.length; i++) {
    var line = lines[i];
    if (/^\S.*:\s*$/.test(line)) {
      cur = { title: trim(line.replace(/:\s*$/, "")), body: "" };
      sections.push(cur);
      continue;
    }
    if (cur) cur.body += line + "\n";
  }
  for (i = 0; i < sections.length; i++) {
    g.diag.push("[ipconfig] " + sections[i].title + (sections[i].body.indexOf(ip) >= 0 ? "  <== فيه " + ip : ""));
  }
  for (i = 0; i < sections.length; i++) {
    if (sections[i].body.indexOf(ip) >= 0) {
      var mac = sections[i].body.match(/([0-9A-Fa-f]{2}-){5}[0-9A-Fa-f]{2}/);
      return { title: sections[i].title, mac: mac ? mac[0].toUpperCase() : "" };
    }
  }
  return null;
}

function macFromGetmac(adapterName) {
  var out = runCommand("cmd /c getmac /v /fo csv");
  var lines = String(out).split(/\r?\n/);
  var wanted = String(adapterName || "").toLowerCase(), i;
  var shortName = wanted.match(/adapter\s+(.+)$/);
  if (shortName) wanted = shortName[1];
  for (i = 0; i < lines.length; i++) {
    var mac = lines[i].match(/([0-9A-Fa-f]{2}-){5}[0-9A-Fa-f]{2}/);
    if (!mac) continue;
    if (!wanted || lines[i].toLowerCase().indexOf(wanted) >= 0) return mac[0].toUpperCase();
  }
  return "";
}

function readWindowsFromRegistry() {
  if (g.windows) return;
  try {
    var s = shell();
    var name = s.RegRead("HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion\\ProductName");
    var build = s.RegRead("HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion\\CurrentBuild");
    g.windows = trim(name + " " + build);
  } catch (e) {
    note("اسم ويندوز من الريجستري", e.message);
  }
}

function readFacts() {
  g.notes = [];
  g.diag = [];
  g.adapter = ""; g.ip = ""; g.gateway = ""; g.mac = ""; g.windows = ""; g.metric = ""; g.source = "";
  try {
    g.computer = trim(shell().ExpandEnvironmentStrings("%COMPUTERNAME%"));
  } catch (e) {
    note("اسم الكمبيوتر", e.message);
  }
  var ok = readFromWmi();
  if (!ok || !g.ip || !g.gateway || !g.adapter) {
    if (!ok) g.diag.push("[fallback] WMI مالقاش، بقرا من أوامر ويندوز");
    var got = readFromCommands();
    if (!got && !g.ip) {
      g.diag.push("[fallback] الأوامر كمان مالقيتش");
    }
  }
  readWindowsFromRegistry();
}

function fillFacts() {
  $("fComputer").innerText = g.computer || "—";
  $("fAdapter").innerText = g.adapter || "—";
  $("fIp").innerText = g.ip || "—";
  $("fGateway").innerText = g.gateway || "—";
  $("fMac").innerText = g.mac || "—";
  $("fMetric").innerText = g.metric || "—";
  $("fWindows").innerText = g.windows || "—";
  $("fSource").innerText = g.source || "مفيش";

  var missing = [];
  if (!g.ip) missing.push("آي بي الجهاز");
  if (!g.gateway) missing.push("بوابة الشبكة");
  if (!g.adapter) missing.push("كارت الشبكة");
  if (!g.mac) missing.push("MAC الكارت");
  if (!g.windows) missing.push("ويندوز");
  g.warnings = missing;

  var box = $("warnBox");
  if (missing.length === 0) {
    box.style.display = "none";
    box.innerHTML = "";
  } else {
    box.style.display = "block";
    box.innerHTML = "<b>بيانات الجهاز ناقصة: " + missing.join(" · ") + "</b><br>" +
      "ممكن تكمل وتحفظ عادي، وهتتكتب في الملف «غير متاح» بدل القيمة الناقصة. " +
      "بس الأفضل تضغط «تشخيص» وتبعت الصورة للمسؤول." +
      (g.notes.length ? "<br><span style=\"font-size:12px\">" + escapeHtml(g.notes.join(" | ")) + "</span>" : "");
  }
  $("diagBox").innerHTML = escapeHtml(diagText());
}

function diagText() {
  var out = [];
  out.push("source: " + (g.source || "-"));
  out.push("computer: " + (g.computer || "-"));
  out.push("adapter: " + (g.adapter || "-"));
  out.push("ip: " + (g.ip || "-"));
  out.push("gateway: " + (g.gateway || "-"));
  out.push("mac: " + (g.mac || "-"));
  out.push("metric: " + (g.metric || "-"));
  out.push("windows: " + (g.windows || "-"));
  out.push("folder: " + (g.folder || "-"));
  out.push("");
  for (var i = 0; i < g.diag.length; i++) out.push(g.diag[i]);
  if (g.notes.length) {
    out.push("");
    out.push("errors:");
    for (i = 0; i < g.notes.length; i++) out.push(" - " + g.notes[i]);
  }
  return out.join("\n");
}

function escapeHtml(v) {
  return String(v).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

// ------------------------------------------------------------------ the form
function addRow() {
  var tbl = $("peopleTable");
  var row = tbl.insertRow(-1);
  var c1 = row.insertCell(-1), c2 = row.insertCell(-1), c3 = row.insertCell(-1);
  gRowCount++;
  c1.innerHTML = '<input type="text" id="pn' + gRowCount + '" maxlength="80" placeholder="الاسم كما هو في العمل">';
  c2.innerHTML = '<input type="text" class="ltr" id="pp' + gRowCount + '" maxlength="11" placeholder="01xxxxxxxxx">';
  c3.innerHTML = '<button type="button" class="del" onclick="removeRow(this)">×</button>';
}

function removeRow(btn) {
  var tbl = $("peopleTable");
  if (tbl.rows.length > 2) {
    var row = btn.parentNode.parentNode;
    tbl.deleteRow(row.rowIndex);
  }
}

function showMsg(text, ok) {
  var m = $("msg");
  m.innerText = text;
  m.style.color = ok ? "#4C5717" : "#8B2500";
}

function showError(text) {
  var m = $("msg");
  if (!m) return;
  m.style.color = "#8B2500";
  m.innerText = text;
}

function valueOrMissing(v) {
  return (v === null || v === undefined || trim(v) === "") ? "غير متاح" : v;
}

function save() {
  var btn = $("btnSave");
  btn.disabled = true;
  btn.innerText = "جارٍ الحفظ…";
  try {
    doSave();
  } catch (e) {
    showError("حصل خطأ وأنا بحفظ الملف: " + e.message + " (رقم " + (e.number || "?") + "). مفيش ملف اتكتب.");
  }
  btn.disabled = false;
  btn.innerText = "حفظ";
}

function doSave() {
  var court = trim($("entity").value);
  if (court.length < 3) {
    showMsg("اكتب اسم المحكمة أو الجهة الأول (3 حروف على الأقل).", false);
    $("entity").focus();
    return;
  }

  var tbl = $("peopleTable"), i, row, name, phone;
  for (i = 1; i < tbl.rows.length; i++) {
    row = tbl.rows[i];
    name = trim(row.cells[0].getElementsByTagName("input")[0].value);
    phone = trim(row.cells[1].getElementsByTagName("input")[0].value);
    if (name.length < 2) {
      showMsg("صف " + i + ": اكتب اسم الموظف.", false);
      return;
    }
    if (phone.length !== 11 || phone.substring(0, 2) !== "01") {
      showMsg("صف " + i + ": رقم الواتساب لازم 11 رقم ويبدأ بـ 01 — المكتوب " + phone.length + " رقم.", false);
      return;
    }
  }

  var folder = g.folder || toolFolder();
  g.folder = folder;
  var f, folderObj;
  try {
    f = fs();
    folderObj = f.GetFolder(folder);
  } catch (e) {
    showMsg("مش قادر أفتح فولدر الحفظ: " + folder + " (" + e.message + ")", false);
    return;
  }

  var courtSlug = safeName(court) || "court";
  var compSlug = safeName(g.computer) || "PC";
  var stampText = stamp();
  var made = 0, msgLines = "", lastPath = "";

  for (i = 1; i < tbl.rows.length; i++) {
    row = tbl.rows[i];
    name = trim(row.cells[0].getElementsByTagName("input")[0].value);
    phone = trim(row.cells[1].getElementsByTagName("input")[0].value);
    var empSlug = safeName(name) || ("employee-" + i);

    // A second run for the same employee on the same machine replaces the earlier file instead
    // of leaving a near-duplicate that looks identical.
    var pattern = (courtSlug + "__" + compSlug + "__" + empSlug + "__").toLowerCase();
    var old = [], en = new Enumerator(folderObj.Files), file;
    for (; !en.atEnd(); en.moveNext()) {
      file = en.item();
      if (String(file.Name).toLowerCase().indexOf(pattern) === 0 && /\.txt$/i.test(file.Name)) old.push(file.Name);
    }
    for (var k = 0; k < old.length; k++) {
      try { f.DeleteFile(folder + "\\" + old[k], true); } catch (e) { note("حذف ملف قديم", e.message); }
    }

    var lines =
      "المحكمة = " + court + "\r\n" +
      "الكمبيوتر = " + valueOrMissing(g.computer) + "\r\n" +
      "الموظف = " + name + "\r\n" +
      "الواتساب = " + phone + "\r\n" +
      "آي بي الجهاز = " + valueOrMissing(g.ip) + "\r\n" +
      "بوابة الشبكة = " + valueOrMissing(g.gateway) + "\r\n" +
      "الكارت = " + valueOrMissing(g.adapter) + "\r\n" +
      "MAC الكارت = " + valueOrMissing(g.mac) + "\r\n" +
      "ويندوز = " + valueOrMissing(g.windows) + "\r\n" +
      "وقت القراءة = " + isoNow() + "\r\n" +
      "نسخة الأداة = 2\r\n";

    var path = folder + "\\" + courtSlug + "__" + compSlug + "__" + empSlug + "__" + stampText + ".txt";
    var out = f.CreateTextFile(path, true, true);
    out.Write(lines);
    out.Close();
    made++;
    lastPath = path;
    msgLines += "<div>" + showName(f.GetFileName(path)) + "</div>";
  }

  showBig(made, msgLines);
  try {
    shell().Run('explorer.exe /select,"' + lastPath + '"', 1, false);
  } catch (e) { note("فتح الفولدر", e.message); }
}

// The name mixes Arabic and Latin, so the engine reorders it on screen. Each segment is wrapped
// in an isolate so what is shown matches the real name on disk.
function showName(n) {
  var parts = String(n).split("__"), out = "", i;
  for (i = 0; i < parts.length; i++) {
    if (i > 0) out += "__";
    out += "\u2066" + parts[i] + "\u2069\u200E";
  }
  return out;
}

function showBig(count, fileList) {
  var box = $("msg");
  box.className = "msg";
  box.innerHTML =
    '<div class="big" style="color:#4C5717">تم إنشاء ملف، أرسله إلى الواتساب على رقم 01550222550</div>' +
    '<div class="big" style="color:#8B2500">كـ «مستند»، مش صورة</div>' +
    (g.warnings && g.warnings.length
      ? '<div style="color:#8B2500;margin-top:6px">تنبيه: بيانات الجهاز ناقصة (' + escapeHtml(g.warnings.join(" · ")) + ') واتكتبت في الملف «غير متاح».</div>'
      : '') +
    '<div style="margin-top:8px">عدد الملفات: ' + count + ' — في الفولدر ده:</div>' +
    '<div class="files"><div>' + showName(g.folder) + '</div>' + fileList + '</div>' +
    '<div style="margin-top:6px">فتحت الفولدر وحددت الملف. لو فيه أكتر من ملف، ابعتهم كلهم مرة واحدة على نفس الرقم.</div>';
}

// ------------------------------------------------------------------ wiring
var gStarted = false;
function init() {
  if (gStarted) return;
  gStarted = true;
  try { window.resizeTo(780, 760); } catch (e) {}
  gRowCount = 0;
  g.folder = toolFolder();
  readFacts();
  fillFacts();
  try { $("entity").focus(); } catch (e) {}
}

function retryFacts() {
  var btn = $("btnRetry");
  btn.disabled = true;
  btn.innerText = "بقرا…";
  try {
    readFacts();
    fillFacts();
  } catch (e) {
    note("إعادة القراءة", e.message);
    fillFacts();
  }
  btn.disabled = false;
  btn.innerText = "إعادة قراءة الجهاز";
}

function toggleDiag() {
  var box = $("diagBox");
  box.style.display = (box.style.display === "block") ? "none" : "block";
}

function wire() {
  $("btnAdd").onclick = addRow;
  $("btnSave").onclick = save;
  $("btnDiag").onclick = toggleDiag;
  $("btnRetry").onclick = retryFacts;
  window.onload = init;
  if (document.readyState === "complete") init();
}

wire();
</script>
</body>
</html>
