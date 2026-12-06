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
function HostWin($token, $user, $over) {
    $w = [ordered]@{ username = $user; failedLogins = 0; deniedFileAccess = 0; restrictedResourceHits = 0
                     processLaunches = 6; suspiciousProcesses = 0; configChangeAttempts = 0
                     offHours = 0; distinctResources = 9 }
    foreach ($k in $over.Keys) { $w[$k] = $over[$k] }
    Api POST host/events ($w | ConvertTo-Json -Compress) $token
}
function Typing($token, $v) { Api POST auth/keystrokes (@{ features = @($v) } | ConvertTo-Json -Compress -Depth 4) $token }
function Show($label, $r) { "{0,-40} HTTP {1}  {2}" -f $label, $r.Code, $r.Body }

$vec = Get-Content "$root\datasets\keystroke\demo_vectors.json" -Raw | ConvertFrom-Json
Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
Api POST auth/register '{"username":"emp2","email":"emp2@example.com","password":"Throwaway-Pass-3"}' | Out-Null
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"
$emp2  = Token "emp2"   "Throwaway-Pass-3"

"--- access and input checks"
Show "no token"                       (Api POST host/events '{}')
Show "employee (no permission)"       (HostWin $emp2 "emp1" @{})
Show "admin, negative count"          (HostWin $admin "emp1" @{ failedLogins = -1 })
Show "admin, unknown user"            (HostWin $admin "ghost" @{})

"--- host windows for emp1"
Show "normal activity"                (HostWin $admin "emp1" @{})
"   host events flagged: " + (Db "SELECT count(*) FROM security_events WHERE source_module='HOST_IDS'")
Show "brute-force burst"              (HostWin $admin "emp1" @{ failedLogins = 14 })
"   alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")
Show "privilege probing burst"        (HostWin $admin "emp1" @{ restrictedResourceHits = 9; deniedFileAccess = 2 })
"   alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")

"--- typing evidence for the same user (3 failed windows in a row)"
1..3 | ForEach-Object { Typing $emp $vec.impostor[$_ - 1] | Out-Null }
"   alerts: " + (Db "SELECT level FROM alerts ORDER BY created_at")
"   emp1 status: " + (Db "SELECT status FROM users WHERE username='emp1'")

"--- totals"
"host windows (flagged):  " + (Db "SELECT flagged, count(*) FROM host_events GROUP BY flagged ORDER BY flagged")
"events:                  " + (Db "SELECT event_type, count(*) FROM security_events GROUP BY 1 ORDER BY 1")
