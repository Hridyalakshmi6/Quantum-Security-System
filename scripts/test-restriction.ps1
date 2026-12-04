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
function Db($sql) { (& psql -U qss_app -d qss_db -h localhost -t -A -F ":" -c $sql) -join "  " }
function Show($label, $r) { "{0,-50} HTTP {1}" -f $label, $r.Code }

Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
Api POST auth/register '{"username":"emp2","email":"emp2@example.com","password":"Throwaway-Pass-3"}' | Out-Null
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"
$emp2  = Token "emp2"   "Throwaway-Pass-3"
$users = (Api GET users $null $admin).Body | ConvertFrom-Json
$empId   = ($users | Where-Object username -eq "emp1").id
$adminId = ($users | Where-Object username -eq "admin1").id

"--- drive emp1 to RESTRICT"
Show "1  emp1 tries to make self ADMIN"        (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
Show "2  same again"                           (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
Show "3  emp1 reads user list (denied)"        (Api GET users $null $emp)
"   emp1 status:   " + (Db "SELECT status FROM users WHERE username='emp1'")
"   emp1 sessions: " + (Db "SELECT status FROM sessions WHERE user_id=$empId")

"--- effects of the restriction"
Show "4  emp1 old token reads resources"       (Api GET resources $null $emp)
Show "5  emp1 login while restricted"          (Api POST auth/login '{"username":"emp1","password":"Throwaway-Pass-2"}')
Show "6  admin lists alerts"                   (Api GET admin/alerts $null $admin)

"--- recovery rules"
Show "7  emp2 tries to restore emp1"           (Api POST "admin/users/$empId/restore" $null $emp2)
Show "8  admin restores own account"           (Api POST "admin/users/$adminId/restore" $null $admin)
Show "9  admin restores emp1"                  (Api POST "admin/users/$empId/restore" $null $admin)
Show "10 admin restores emp1 again"            (Api POST "admin/users/$empId/restore" $null $admin)
"   emp1 status:   " + (Db "SELECT status FROM users WHERE username='emp1'")
Show "11 emp1 old token after restore"         (Api GET resources $null $emp)
$emp = Token "emp1" "Throwaway-Pass-2"
Show "12 emp1 logs in again, reads resources"  (Api GET resources $null $emp)
Show "13 emp1 one denied request after restore" (Api GET users $null $emp)
"   emp1 status:   " + (Db "SELECT status FROM users WHERE username='emp1'")
"   alerts:        " + (Db "SELECT level, status FROM alerts ORDER BY created_at, risk_score")
