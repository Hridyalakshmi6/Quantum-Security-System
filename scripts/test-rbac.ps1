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
function Show($label, $r) { "{0,-34} HTTP {1}  {2}" -f $label, $r.Code, $r.Body }
function Token($u, $p) { ((Api POST auth/login "{`"username`":`"$u`",`"password`":`"$p`"}").Body | ConvertFrom-Json).token }

# first registered account becomes ADMIN, so admin1 goes first (409 if it already exists)
Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2"}' | Out-Null

$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"

Show "no token  -> GET /users" (Api GET users)
Show "employee  -> GET /users" (Api GET users $null $emp)
$r = Api GET users $null $admin
Show "admin     -> GET /users" $r
"password hash in response?        " + ($r.Body -match "password")
