# Retrain password gate: lockout behaviour. Adds one throwaway user; does not wipe data.
. "$PSScriptRoot\load-env.ps1"
$env:PGPASSWORD = $env:DB_PASSWORD
$base = "http://localhost:8081/api"
$script:fail = 0

function Api($method, $path, $json, $token) {
    $a = @("-s", "-X", $method, "$base/$path", "-w", "`n%{http_code}")
    if ($json)  { $f = Join-Path $env:TEMP "req.json"; Set-Content $f $json -Encoding ascii
                  $a += @("-H", "Content-Type: application/json", "-d", "@$f") }
    if ($token) { $a += @("-H", "Authorization: Bearer $token") }
    $out = (& curl.exe @a) -join "`n"
    $i = $out.LastIndexOf("`n")
    [pscustomobject]@{ Code = $out.Substring($i + 1); Body = $out.Substring(0, $i) }
}
function Db($sql) { (& psql -U qss_app -d qss_db -h localhost -t -A -F ":" -c $sql) -join "; " }
function Check($label, $ok, $detail) {
    if ($ok) { "  PASS  $label" } else { "  FAIL  $label   [$detail]"; $script:fail++ }
}

$name = "lock" + (Get-Random -Maximum 99999)
$pass = "Throwaway-Pass-L1"
$loginBody = "{`"username`":`"$name`",`"password`":`"$pass`"}"
Api POST auth/register "{`"username`":`"$name`",`"email`":`"${name}@example.com`",`"password`":`"$pass`"}" | Out-Null
$tok = ((Api POST auth/login $loginBody).Body | ConvertFrom-Json).token
if (-not $tok) { "Could not log in as $name (is the backend running?)"; exit 1 }
"=== Retrain lockout test (user $name) ==="

$codes = 1..5 | ForEach-Object { (Api POST enrolment/train '{"password":"wrong-password-1"}' $tok).Code }
Check "five wrong passwords are each refused with 403" (($codes | Where-Object { $_ -ne "403" }).Count -eq 0) ($codes -join " ")
Check "the account is now locked" ((Db "SELECT locked_until IS NOT NULL AND locked_until > now() FROM users WHERE username='$name'") -eq "t") "not locked"

$r = Api POST enrolment/train "{`"password`":`"$pass`"}" $tok
Check "the CORRECT password is refused while locked (403, not 409)" ($r.Code -eq "403") "HTTP $($r.Code) $($r.Body)"
$r = Api POST auth/login $loginBody
Check "a fresh login is refused while locked (401)" ($r.Code -eq "401") "HTTP $($r.Code)"

Check "six MODEL_RETRAIN_DENIED audit rows for this user" ((Db "SELECT count(*) FROM audit_logs a JOIN users u ON u.id = a.actor_user_id WHERE a.action='MODEL_RETRAIN_DENIED' AND u.username='$name'") -eq "6") "count differs"
Check "no password text appears in any audit details" ((Db "SELECT count(*) FROM audit_logs WHERE details::text LIKE '%wrong-password-1%' OR details::text LIKE '%$pass%'") -eq "0") "password leaked"

$locked = Db "SELECT count(*) FROM audit_logs a JOIN users u ON u.id = a.actor_user_id WHERE a.action='ACCOUNT_LOCKED' AND u.username='$name'"
Check "one ACCOUNT_LOCKED audit row for this user" ($locked -eq "1") "count $locked"
$failed = Db "SELECT count(*) FROM security_events e JOIN users u ON u.id = e.user_id WHERE e.event_type='RETRAIN_PASSWORD_FAILED' AND u.username='$name'"
Check "five RETRAIN_PASSWORD_FAILED security events for this user" ($failed -eq "5") "count $failed"
Check "retrain-failure events use AUTH_ML / MEDIUM / 25" ((Db "SELECT count(*) FROM security_events e JOIN users u ON u.id = e.user_id WHERE e.event_type='RETRAIN_PASSWORD_FAILED' AND u.username='$name' AND e.source_module='AUTH_ML' AND e.severity='MEDIUM' AND e.risk_score=25") -eq "5") "attributes differ"
Check "no password text appears in any security event" ((Db "SELECT count(*) FROM security_events WHERE description LIKE '%wrong-password-1%' OR details::text LIKE '%wrong-password-1%' OR details::text LIKE '%$pass%'") -eq "0") "password leaked"

"`n=== $(if ($script:fail) { "$($script:fail) CHECK(S) FAILED" } else { "All checks passed" }) ==="
"The lock clears itself after 15 minutes. The throwaway user can stay."
exit $script:fail
