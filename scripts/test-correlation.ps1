. "$PSScriptRoot\load-env.ps1"
$env:PGPASSWORD = $env:DB_PASSWORD
$base = "http://localhost:8081/api"

function Api($method, $path, $json, $token) {
    $a = @("-s", "-X", $method, "$base/$path", "-w", "`n%{http_code}")
    if ($json)  { $f = Join-Path $env:TEMP "req.json"; Set-Content $f $json -Encoding ascii
                  $a += @("-H", "Content-Type: application/json", "-d", "@$f") }
    if ($token) { $a += @("-H", "Authorization: Bearer $token") }
    $out = (& curl.exe @a) -join "`n"
    $i = $out.LastIndexOf("`n")
    [pscustomobject]@{ Code = $out.Substring($i + 1); Body = $out.Substring(0, $i) }
}
function Token($u, $p) { ((Api POST auth/login "{`"username`":`"$u`",`"password`":`"$p`"}").Body | ConvertFrom-Json).token }
function Alerts {
    $r = & psql -U qss_app -d qss_db -h localhost -t -A -F ":" -c "SELECT level, risk_score FROM alerts ORDER BY created_at, risk_score"
    if ($r) { ($r -join "  ") } else { "(none)" }
}
function Step($label, $r) { "{0,-44} HTTP {1}   alerts: {2}" -f $label, $r.Code, (Alerts) }

Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"
$users = (Api GET users $null $admin).Body | ConvertFrom-Json
$empId = ($users | Where-Object username -eq "emp1").id

Step "1 employee tries to make self ADMIN"        (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
Step "2 same attempt again"                       (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
Step "3 employee reads user list (no permission)" (Api GET users $null $emp)
Step "4 another denied request"                   (Api GET users $null $emp)
Step "5 employee reads resources (allowed)"       (Api GET resources $null $emp)
Step "6 admin reads user list (allowed)"          (Api GET users $null $admin)
