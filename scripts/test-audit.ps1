. "$PSScriptRoot\load-env.ps1"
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

Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"

"no token  GET /admin/audit   HTTP " + (Api GET admin/audit).Code
"employee  GET /admin/audit   HTTP " + (Api GET admin/audit $null $emp).Code
$r = Api GET admin/audit $null $admin
"admin     GET /admin/audit   HTTP " + $r.Code
$rows = $r.Body | ConvertFrom-Json
"rows returned: " + $rows.Count
$rows | Select-Object -First 5 createdAt, actor, action, targetId | Format-Table

"--- permissions the dashboard will use (from /auth/me)"
"admin1: " + ((Api GET auth/me $null $admin).Body | ConvertFrom-Json).permissions.Count + " permissions"
"emp1:   " + (((Api GET auth/me $null $emp).Body | ConvertFrom-Json).permissions -join ", ")
