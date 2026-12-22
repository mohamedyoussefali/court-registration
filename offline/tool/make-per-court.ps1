# make-per-court.ps1 — builds one small package per court from courts.csv.
# Each package is the same tool with court-fixed.txt inside, so the employee
# never types a court name. Output: per-court\court-<NN>.zip
param([string]$Root = "")

$ErrorActionPreference = 'Stop'
if ($Root -eq "") { $Root = (Get-Location).Path }
$Root = (Resolve-Path $Root).Path

$csv = Join-Path $Root 'courts.csv'
if (-not (Test-Path $csv)) { Write-Host "courts.csv not found next to this script" -ForegroundColor Red; exit 1 }

$courts = New-Object System.Collections.ArrayList
foreach ($line in [System.IO.File]::ReadAllLines($csv, [System.Text.Encoding]::UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    if ($t -match '^(?i)court$' -or $t -eq 'المحكمة') { continue }
    if ($t.StartsWith('"') -and $t.EndsWith('"') -and $t.Length -gt 1) { $t = $t.Substring(1, $t.Length - 2).Trim() }
    if ($t -ne '' -and -not $courts.Contains($t)) { [void]$courts.Add($t) }
}
if ($courts.Count -eq 0) { Write-Host "courts.csv has no courts" -ForegroundColor Red; exit 1 }

$out = Join-Path $Root 'per-court'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Path $out | Out-Null

$n = 0
foreach ($court in $courts) {
    $n++
    $num = ('{0:00}' -f $n)
    $work = Join-Path $out ("court-$num")
    New-Item -ItemType Directory -Path $work | Out-Null
    Copy-Item (Join-Path $Root 'سجّل-بياناتك.bat') $work
    Copy-Item (Join-Path $Root 'courts.csv') $work
    Copy-Item (Join-Path $Root 'tool') $work -Recurse
    [System.IO.File]::WriteAllText((Join-Path $work 'court-fixed.txt'), $court + "`r`n", (New-Object System.Text.UTF8Encoding($true)))
    $zip = Join-Path $out ("court-$num.zip")
    Compress-Archive -Path (Join-Path $work '*') -DestinationPath $zip -Force
    Remove-Item $work -Recurse -Force
    Write-Host ("court-$num.zip  <-  $court")
}
Write-Host ""
Write-Host "Done: $($courts.Count) packages in $out" -ForegroundColor Green
