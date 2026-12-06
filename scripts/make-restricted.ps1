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

$emp = Token "emp1" "Throwaway-Pass-2"
if (-not $emp) { "emp1 cannot log in (restricted, locked or missing). Restore it from the Alerts page first."; exit 1 }
$admin = Token "admin1" "Throwaway-Pass-1"
$users = (Api GET users $null $admin).Body | ConvertFrom-Json
$empId = ($users | Where-Object username -eq "emp1").id

1..2 | ForEach-Object { Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp | Out-Null }
Api GET users $null $emp | Out-Null
"emp1 status: " + (& psql -U qss_app -d qss_db -h localhost -t -A -c "SELECT status FROM users WHERE username='emp1'")
(Api GET admin/alerts $null $admin).Body | ConvertFrom-Json |
    Select-Object username, level, userId, userStatus, status | Format-Table
