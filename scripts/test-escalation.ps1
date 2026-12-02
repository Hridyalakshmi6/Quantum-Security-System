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
function Show($label, $r) { "{0,-46} HTTP {1}" -f $label, $r.Code }
function Token($u, $p) { ((Api POST auth/login "{`"username`":`"$u`",`"password`":`"$p`"}").Body | ConvertFrom-Json).token }
function RoleOf($name) { $all = (Api GET users $null $admin).Body | ConvertFrom-Json; ($all | Where-Object username -eq $name).roles -join "," }

Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"
$users = (Api GET users $null $admin).Body | ConvertFrom-Json
$empId   = ($users | Where-Object username -eq "emp1").id
$adminId = ($users | Where-Object username -eq "admin1").id

Show "1  employee makes self ADMIN"                (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
"   emp1 role afterwards: " + (RoleOf "emp1")
Show "2  employee reads resources"                 (Api GET resources $null $emp)
Show "3  employee writes resources"                (Api POST resources $null $emp)
Show "4  admin demotes emp1 to GUEST"              (Api PUT "admin/users/$empId/role" '{"role":"GUEST"}' $admin)
Show "5  guest reads resources (same old token)"   (Api GET resources $null $emp)
Show "6  guest writes resources"                   (Api POST resources $null $emp)
Show "7  guest makes self ADMIN"                   (Api PUT "admin/users/$empId/role" '{"role":"ADMIN"}' $emp)
1..3 | ForEach-Object { Show "8  repeated guest write #$_" (Api POST resources $null $emp) }
Show "9  admin changes own role"                   (Api PUT "admin/users/$adminId/role" '{"role":"GUEST"}' $admin)
Show "10 admin assigns unknown role SUPERUSER"     (Api PUT "admin/users/$empId/role" '{"role":"SUPERUSER"}' $admin)
Show "11 admin changes unknown user 9999"          (Api PUT "admin/users/9999/role" '{"role":"GUEST"}' $admin)
Show "12 admin restores emp1 to EMPLOYEE"          (Api PUT "admin/users/$empId/role" '{"role":"EMPLOYEE"}' $admin)
Show "13 employee writes again (immediate effect)" (Api POST resources $null $emp)
"   emp1 role at the end: " + (RoleOf "emp1")
