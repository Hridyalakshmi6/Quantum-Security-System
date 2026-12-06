. "$PSScriptRoot\load-env.ps1"
$env:PGPASSWORD = $env:DB_PASSWORD
$root = Split-Path $PSScriptRoot -Parent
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
function Db($sql) { (& psql -U qss_app -d qss_db -h localhost -t -A -F ":" -c $sql) -join "  " }
function Window($token, $v) { Api POST auth/keystrokes (@{ features = @($v) } | ConvertTo-Json -Compress -Depth 4) $token }

$vec = Get-Content "$root\datasets\keystroke\demo_vectors.json" -Raw | ConvertFrom-Json

Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
$emp = Token "emp1" "Throwaway-Pass-2"

"--- input checks"
"no token                  HTTP " + (Api POST auth/keystrokes '{"features":[1]}').Code
"wrong number of values    HTTP " + (Api POST auth/keystrokes '{"features":[0.1,0.2]}' $emp).Code

"--- 5 genuine windows"
$codes = 1..5 | ForEach-Object { (Window $emp $vec.genuine[$_ - 1]).Code }
"HTTP codes: " + ($codes -join " ")
"events: " + (Db "SELECT count(*) FROM security_events")

"--- 3 impostor windows (first 3 failed windows in a row)"
$codes = 1..3 | ForEach-Object { (Window $emp $vec.impostor[$_ - 1]).Code }
"HTTP codes: " + ($codes -join " ")
"events: " + (Db "SELECT event_type, count(*) FROM security_events GROUP BY 1")
"alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")

"--- 3 more impostor windows (6 in a row)"
$codes = 4..6 | ForEach-Object { (Window $emp $vec.impostor[$_ - 1]).Code }
"HTTP codes: " + ($codes -join " ")
"alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")

"--- the same user also tries a forbidden admin page"
"GET /users (employee)     HTTP " + (Api GET users $null $emp).Code
"alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")
"emp1 status: " + (Db "SELECT status FROM users WHERE username='emp1'")

"--- totals"
"auth windows (matched):   " + (Db "SELECT matched, count(*) FROM authentication_logs GROUP BY matched ORDER BY matched")
"events:                   " + (Db "SELECT event_type, count(*) FROM security_events GROUP BY 1 ORDER BY 1")
