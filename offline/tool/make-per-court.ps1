# make-per-court.ps1 — builds the tool files from courts.csv.
#
# 1) writes the generic tool at the root: سجّل-بياناتك.hta, with the whole court list inside.
# 2) writes one file per court in per-court\ : <NN>-<court>.hta, with the court fixed inside,
#    so a court can be sent one file and the employee never picks a court.
#
# Each output is a single self-contained .hta — nothing else has to travel with it.
param([string]$Root = "")

$ErrorActionPreference = 'Stop'
if ($Root -eq "") { $Root = (Get-Location).Path }
$Root = (Resolve-Path $Root).Path

$templatePath = Join-Path $Root 'tool\collector.hta'
if (-not (Test-Path $templatePath)) { Write-Host "tool\collector.hta is missing" -ForegroundColor Red; exit 1 }
$template = [System.IO.File]::ReadAllText($templatePath, [System.Text.Encoding]::UTF8)

$csv = Join-Path $Root 'courts.csv'
if (-not (Test-Path $csv)) { Write-Host "courts.csv is missing" -ForegroundColor Red; exit 1 }

$courts = New-Object System.Collections.ArrayList
foreach ($line in [System.IO.File]::ReadAllLines($csv, [System.Text.Encoding]::UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    if ($t -match '^(?i)court$' -or $t -eq 'المحكمة') { continue }
    if ($t.StartsWith('"') -and $t.EndsWith('"') -and $t.Length -gt 1) { $t = $t.Substring(1, $t.Length - 2).Trim() }
    if ($t -ne '' -and -not $courts.Contains($t)) { [void]$courts.Add($t) }
}
if ($courts.Count -eq 0) { Write-Host "courts.csv has no courts" -ForegroundColor Red; exit 1 }

function JsString([string]$value) {
    return '"' + ($value -replace '\\', '\\\\' -replace '"', '\"') + '"'
}

function Build([string]$fixedCourt, [System.Collections.ArrayList]$list) {
    $array = ($list | ForEach-Object { JsString $_ }) -join ', '
    $block = "var COURTS = [" + $array + "];`r`nvar FIXED_COURT = " + (JsString $fixedCourt) + ";"
    return $template -replace '(?m)^var COURTS = \[.*\];\r?\nvar FIXED_COURT = ".*";$', $block
}

$utf8Bom = New-Object System.Text.UTF8Encoding($true)

$generic = Build "" $courts
[System.IO.File]::WriteAllText((Join-Path $Root 'سجّل-بياناتك.hta'), $generic, $utf8Bom)
Write-Host ("سجّل-بياناتك.hta  <-  " + $courts.Count + " محكمة")

$out = Join-Path $Root 'per-court'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Path $out | Out-Null

$n = 0
foreach ($court in $courts) {
    $n++
    $num = ('{0:00}' -f $n)
    $safe = ($court -replace '[\\/:*?"<>|]', '-').Trim()
    if ($safe.Length -gt 60) { $safe = $safe.Substring(0, 60) }
    $path = Join-Path $out ("$num-$safe.hta")
    $one = New-Object System.Collections.ArrayList
    [void]$one.Add($court)
    [System.IO.File]::WriteAllText($path, (Build $court $one), $utf8Bom)
    Write-Host ("per-court\$num-$safe.hta")
}
Write-Host ""
Write-Host ("Done: the generic tool + " + $courts.Count + " single-court files in per-court") -ForegroundColor Green
