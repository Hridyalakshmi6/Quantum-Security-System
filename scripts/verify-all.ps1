$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
. "$PSScriptRoot\load-env.ps1"
$py = "C:\venvs\qss\Scripts\python.exe"
$results = [ordered]@{}

function Step($name, [scriptblock]$body) {
    Write-Host "`n=== $name ===" -ForegroundColor Cyan
    try { & $body; $ok = ($LASTEXITCODE -eq 0 -or $null -eq $LASTEXITCODE) }
    catch { Write-Host $_.Exception.Message; $ok = $false }
    $script:results[$name] = if ($ok) { "PASS" } else { "FAIL" }
}

Step "Python tests (pytest)"   { & $py -m pytest tests -q }
Step "Frontend tests (vitest)" { Push-Location frontend; npx vitest run; $c = $LASTEXITCODE; Pop-Location; $global:LASTEXITCODE = $c }
Step "Frontend build"          { Push-Location frontend; npm run build; $c = $LASTEXITCODE; Pop-Location; $global:LASTEXITCODE = $c }

Step "ML service /ml/health (needs start-ml.ps1 running)" {
    $r = Invoke-RestMethod http://localhost:8000/ml/health -Headers @{ "X-Internal-Key" = $env:ML_INTERNAL_KEY }
    Write-Host ($r | ConvertTo-Json -Compress)
    $global:LASTEXITCODE = if ($r.status -eq "UP") { 0 } else { 1 }
}
Step "Java -> ML chain /api/health (needs backend running)" {
    $r = Invoke-RestMethod http://localhost:8081/api/health
    Write-Host ($r | ConvertTo-Json -Compress)
    $global:LASTEXITCODE = if ($r.backend -eq "UP" -and $r.mlService.status -eq "UP") { 0 } else { 1 }
}

Write-Host "`n=========== SUMMARY ===========" -ForegroundColor Cyan
$results.GetEnumerator() | ForEach-Object {
    Write-Host ("{0,-6} {1}" -f $_.Value, $_.Key) -ForegroundColor $(if ($_.Value -eq "PASS") { "Green" } else { "Red" })
}