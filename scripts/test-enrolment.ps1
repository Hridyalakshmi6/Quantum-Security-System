# End-to-end test of real enrolment. Wipes the development test data first.
. "$PSScriptRoot\load-env.ps1"
$env:PGPASSWORD = $env:DB_PASSWORD
$root = Split-Path $PSScriptRoot -Parent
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
function Token($u, $p) { ((Api POST auth/login "{`"username`":`"$u`",`"password`":`"$p`"}").Body | ConvertFrom-Json).token }
function Db($sql) { (& psql -U qss_app -d qss_db -h localhost -t -A -F ":" -c $sql) -join "; " }
function Check($label, $ok, $detail) {
    if ($ok) { "  PASS  $label" } else { "  FAIL  $label   [$detail]"; $script:fail++ }
}

# Synthetic typists: each has its own rhythm (centre), plus a little noise. Plumbing test only.
$rng = [System.Random]::new(42)
function Sample($i) {
    1..21 | ForEach-Object {
        $j = $_
        $centre = (0.06 + 0.02 * $i) * (1 + 0.1 * [math]::Cos($j + $i))
        [math]::Round($centre + ($rng.NextDouble() - 0.5) * 0.012, 5)
    }
}
function Body($i) { @{ features = @(Sample $i) } | ConvertTo-Json -Compress -Depth 4 }
function PwBody($p) { @{ password = $p } | ConvertTo-Json -Compress }
function PostSamples($tok, $i, $n) {
    $bad = 0
    1..$n | ForEach-Object { if ((Api POST enrolment/samples (Body $i) $tok).Code -ne "202") { $bad++ } }
    $bad
}

"=== Enrolment end-to-end test ==="
"This wipes the development test data. Do not run it on real data."

$problems = @()
if ((Api GET health).Body -notmatch '"backend":"UP"') { $problems += "backend not reachable on :8081" }
elseif ((Api GET health).Body -notmatch '"status":"UP"') { $problems += "ML service not reachable on :8000" }
if ($problems.Count) { "Cannot run:"; $problems | ForEach-Object { "  - $_" }; exit 1 }

& psql -U qss_app -d qss_db -h localhost -q -c "TRUNCATE audit_logs, sessions, user_roles, security_events, alerts, authentication_logs, host_events, enrolment_samples, behaviour_model_status, users RESTART IDENTITY;"
foreach ($u in "enr1","enr2","enr3","enr4") {
    Remove-Item "$root\models\authentication\v2\$u" -Recurse -Force -ErrorAction SilentlyContinue
}

$pw = @{ enr1 = "Throwaway-Pass-E1"; enr2 = "Throwaway-Pass-E2"; enr3 = "Throwaway-Pass-E3"; enr4 = "Throwaway-Pass-E4" }
Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}' | Out-Null
$tok = @{}
foreach ($u in $pw.Keys) {
    Api POST auth/register "{`"username`":`"$u`",`"email`":`"${u}@example.com`",`"password`":`"$($pw[$u])`"}" | Out-Null
    $tok[$u] = Token $u $pw[$u]
}

"`n[1] Input checks"
$r = Api POST enrolment/samples '{"features":[0.1]}'
Check "no token is refused" ($r.Code -eq "401") "HTTP $($r.Code)"
$r = Api POST enrolment/samples '{"features":[0.1,0.2]}' $tok["enr1"]
Check "wrong number of values is refused" ($r.Code -eq "400") "HTTP $($r.Code)"

"`n[2] Gate: no samples yet"
$r = Api POST enrolment/train '{}' $tok["enr1"]
Check "retraining without the password is refused" ($r.Code -eq "400" -or $r.Code -eq "403") "HTTP $($r.Code)"
# Probe the wrong-password gate with enr4, not enr1: a retrain failure now records a 25-point
# security event, and adding that to enr1's later typing-mismatch risk would restrict enr1
# before the stranger-window checks below could finish.
$r = Api POST enrolment/train (PwBody "definitely-wrong") $tok["enr4"]
Check "wrong password is refused with 403" ($r.Code -eq "403") "HTTP $($r.Code) $($r.Body)"
Check "MODEL_RETRAIN_DENIED audit row written" ((Db "SELECT count(*) FROM audit_logs WHERE action='MODEL_RETRAIN_DENIED'") -eq "1") "no row"
$r = Api POST enrolment/train (PwBody $pw["enr1"]) $tok["enr1"]
Check "training refused with 409" ($r.Code -eq "409") "HTTP $($r.Code)"
Check "reason says how many samples are missing" ($r.Body -match "0/40") $r.Body

"`n[3] Gate: enough own samples, but no other enrolled users"
Check "45 samples stored" ((PostSamples $tok["enr1"] 1 45) -eq 0) "some posts failed"
$st = (Api GET enrolment/status $null $tok["enr1"]).Body | ConvertFrom-Json
Check "status reports 45 samples" ($st.sampleCount -eq 45) "got $($st.sampleCount)"
Check "status is INSUFFICIENT_IMPOSTORS" ($st.status -eq "INSUFFICIENT_IMPOSTORS") "got $($st.status)"
$r = Api POST enrolment/train (PwBody $pw["enr1"]) $tok["enr1"]
Check "training refused (needs other users)" ($r.Code -eq "409" -and $r.Body -match "other enrolled users") "HTTP $($r.Code) $($r.Body)"

"`n[4] Two other users enrol: still below the minimum of three"
PostSamples $tok["enr2"] 2 45 | Out-Null
PostSamples $tok["enr3"] 3 45 | Out-Null
$r = Api POST enrolment/train (PwBody $pw["enr1"]) $tok["enr1"]
Check "training still refused with only 2 others" ($r.Code -eq "409") "HTTP $($r.Code)"

"`n[5] Third other user enrols: training is allowed"
PostSamples $tok["enr4"] 4 45 | Out-Null
$r = Api POST enrolment/train (PwBody $pw["enr1"]) $tok["enr1"]
Check "training succeeds (HTTP 200)" ($r.Code -eq "200") "HTTP $($r.Code) $($r.Body)"
if ($r.Code -eq "200") {
    $st = $r.Body | ConvertFrom-Json
    Check "status is ACTIVE" ($st.status -eq "ACTIVE") "got $($st.status)"
    "        threshold: $($st.threshold)"
}
$meta = "$root\models\authentication\v2\enr1\metadata.json"
Check "model file written to v2" (Test-Path "$root\models\authentication\v2\enr1\model.joblib") "missing"
if (Test-Path $meta) {
    $m = Get-Content $meta -Raw | ConvertFrom-Json
    Check "metadata says no CMU data was used" ($m.data_source -match "no CMU data") $m.data_source
    "        trained on: genuine=$($m.n_genuine) impostor=$($m.n_impostor)"
}
Check "MODEL_ENROLLED audit row written" ((Db "SELECT count(*) FROM audit_logs WHERE action='MODEL_ENROLLED'") -eq "1") "no row"

"`n[6] Sample cap: refuse a new sample at 200 without deleting older ones"
Check "155 more samples stored for enr2 (reaching 200)" ((PostSamples $tok["enr2"] 2 155) -eq 0) "some posts failed"
$st = (Api GET enrolment/status $null $tok["enr2"]).Body | ConvertFrom-Json
Check "enr2 has exactly 200 samples" ($st.sampleCount -eq 200) "got $($st.sampleCount)"
$r = Api POST enrolment/samples (Body 2) $tok["enr2"]
Check "the 201st sample is refused with 409" ($r.Code -eq "409") "HTTP $($r.Code) $($r.Body)"
Check "old samples were not deleted" ((Db "SELECT count(*) FROM enrolment_samples WHERE user_id=(SELECT id FROM users WHERE username='enr2')") -eq "200") "count changed"

"`n[7] The new model is used for live scoring (10 genuine windows, then 10 from an unseen stranger)"
$codes = 1..10 | ForEach-Object { (Api POST auth/keystrokes (Body 1) $tok["enr1"]).Code }
Check "genuine windows accepted by the API (202)" (($codes | Where-Object { $_ -ne "202" }).Count -eq 0) ($codes -join " ")
$codes = 1..10 | ForEach-Object { (Api POST auth/keystrokes (Body 6) $tok["enr1"]).Code }
Check "stranger windows accepted by the API (202)" (($codes | Where-Object { $_ -ne "202" }).Count -eq 0) ($codes -join " ")
$gen = [int](Db "SELECT count(*) FILTER (WHERE matched) FROM (SELECT matched FROM authentication_logs ORDER BY id LIMIT 10) t")
$imp = [int](Db "SELECT count(*) FILTER (WHERE NOT matched) FROM (SELECT matched FROM authentication_logs ORDER BY id OFFSET 10) t")
"        genuine windows matched: $gen/10    stranger windows rejected: $imp/10"
Check "most genuine windows matched (at least 5/10)" ($gen -ge 5) "matched $gen"
Check "most stranger windows rejected (at least 9/10)" ($imp -ge 9) "rejected $imp"
"        typing-mismatch events recorded: " + (Db "SELECT count(*) FROM security_events WHERE event_type='BEHAVIOUR_MISMATCH'")

"`n[8] A user with no model"
$r = Api POST auth/keystrokes (Body 2) $tok["enr2"]
Check "enr2 has no model yet (409)" ($r.Code -eq "409") "HTTP $($r.Code)"

"`n=== $(if ($script:fail) { "$($script:fail) CHECK(S) FAILED" } else { "All checks passed" }) ==="
"Synthetic typists: this tests the plumbing and the gates, not real typing accuracy."
exit $script:fail
