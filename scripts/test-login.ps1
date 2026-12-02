$base = "http://localhost:8081/api/auth"

function Api($method, $path, $json, $token) {
    $a = @("-s", "-X", $method, "$base/$path", "-w", "`n%{http_code}")
    if ($json)  { $f = Join-Path $env:TEMP "req.json"; Set-Content $f $json -Encoding ascii
                  $a += @("-H", "Content-Type: application/json", "-d", "@$f") }
    if ($token) { $a += @("-H", "Authorization: Bearer $token") }
    $out = (& curl.exe @a) -join "`n"
    $i = $out.LastIndexOf("`n")
    [pscustomobject]@{ Code = $out.Substring($i + 1); Body = $out.Substring(0, $i) }
}
function Show($label, $r) { "{0,-30} HTTP {1}  {2}" -f $label, $r.Code, $r.Body }

$r = Api POST login '{"username":"admin1","password":"Throwaway-Pass-1"}'
Show "login admin1 (correct)" $r
$token = ($r.Body | ConvertFrom-Json).token
Show "me with token" (Api GET me $null $token)
Show "me without token" (Api GET me)
Show "admin1 wrong password" (Api POST login '{"username":"admin1","password":"wrong-password-1"}')
Show "unknown user" (Api POST login '{"username":"nobody","password":"wrong-password-1"}')
1..5 | ForEach-Object { Show "sneaky wrong #$_" (Api POST login '{"username":"sneaky","password":"wrong-password-1"}') }
Show "sneaky correct (locked)" (Api POST login '{"username":"sneaky","password":"Throwaway-Pass-3"}')
Show "logout" (Api POST logout $null $token)
Show "me after logout" (Api GET me $null $token)
