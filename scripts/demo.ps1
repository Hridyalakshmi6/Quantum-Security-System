# Full-system demonstration. Wipes the development test data first.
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
function Db($sql) { (& psql -U qss_app -d qss_db -h localhost -t -A -F " " -c $sql) -join "; " }
function Step($n, $text) { "`n[$n] $text" }
function State {
    "     open alerts: " + $(if ($l = Db "SELECT string_agg(level, ' > ' ORDER BY created_at) FROM alerts WHERE status <> 'RESOLVED'") { $l } else { "none" }) +
    "   |   emp1 account: " + (Db "SELECT status FROM users WHERE username='emp1'")
}
function HostWin($token, $over) {
    $w = [ordered]@{ username = "emp1"; failedLogins = 0; deniedFileAccess = 0; restrictedResourceHits = 0
                     processLaunches = 6; suspiciousProcesses = 0; configChangeAttempts = 0
                     offHours = 0; distinctResources = 9 }
    foreach ($k in $over.Keys) { $w[$k] = $over[$k] }
    Api POST host/events ($w | ConvertTo-Json -Compress) $token
}
function Typing($token, $v) { Api POST auth/keystrokes (@{ features = @($v) } | ConvertTo-Json -Compress -Depth 4) $token }

"=== Quantum security system demo ==="
"This wipes the development test data (users, events, alerts, audit log). Do not run it on real data."

# ---- preflight ----
$problems = @()
if ((Api GET health).Body -notmatch '"backend":"UP"') { $problems += "backend is not reachable on :8081 (run scripts\start-backend.ps1)" }
elseif ((Api GET health).Body -notmatch '"status":"UP"') { $problems += "ML service is not reachable on :8000 (run scripts\start-ml.ps1)" }
$vecFile = "$root\datasets\keystroke\demo_vectors.json"
if (-not (Test-Path $vecFile)) { $problems += "demo typing vectors missing (run train_demo_user.py and make_demo_vectors.py for emp1 s002)" }
if (-not (Test-Path "$root\models\authentication\v1\emp1\model.joblib")) { $problems += "demo model for emp1 missing" }
if (-not (Test-Path "$root\models\host\v1\random_forest.joblib")) { $problems += "host model missing (run train_host.py)" }
if ($problems.Count) { "`nCannot run:"; $problems | ForEach-Object { "  - $_" }; exit 1 }
$vec = Get-Content $vecFile -Raw | ConvertFrom-Json

& psql -U qss_app -d qss_db -h localhost -q -c "TRUNCATE audit_logs, sessions, user_roles, security_events, alerts, authentication_logs, host_events, enrolment_samples, behaviour_model_status, users RESTART IDENTITY;"

Step 1 "Register an administrator and an employee (the first account becomes ADMIN; roles are chosen by the server)"
$r1 = Api POST auth/register '{"username":"admin1","email":"admin1@example.com","password":"Throwaway-Pass-1"}'
$r2 = Api POST auth/register '{"username":"emp1","email":"emp1@example.com","password":"Throwaway-Pass-2","role":"ADMIN"}'
"     admin1 -> " + $r1.Body
"     emp1 asked for ADMIN in the request -> " + $r2.Body
$admin = Token "admin1" "Throwaway-Pass-1"
$emp   = Token "emp1"   "Throwaway-Pass-2"

Step 2 "emp1 types normally (5 windows that match the registered typing pattern)"
$c = 1..5 | ForEach-Object { (Typing $emp $vec.genuine[$_ - 1]).Code }
"     HTTP " + ($c -join " ") + " (accepted; the verdict is not returned to the user)"
State

Step 3 "Someone else is typing as emp1 (3 non-matching windows in a row)"
$c = 1..3 | ForEach-Object { (Typing $emp $vec.impostor[$_ - 1]).Code }
"     HTTP " + ($c -join " ")
State

Step 4 "emp1 asks for the user list, an admin-only page: a permission denial"
"     user list -> HTTP " + (Api GET users $null $emp).Code + " (forbidden; enforced on the server)"
State

Step 5 "The host reports normal activity, then a burst of failed logins"
$n = HostWin $admin @{}
$b = HostWin $admin @{ failedLogins = 14 }
"     normal window : " + ($n.Body | ConvertFrom-Json | ForEach-Object { "flagged=" + $_.flagged + " score=" + [math]::Round($_.score, 4) })
"     failed logins : " + ($b.Body | ConvertFrom-Json | ForEach-Object { "flagged=" + $_.flagged + " score=" + [math]::Round($_.score, 4) })
State
Step 6 "What emp1 can still do"
"     old token on a resource -> HTTP " + (Api GET resources $null $emp).Code + " (session restricted)"
"     new login               -> HTTP " + (Api POST auth/login '{"username":"emp1","password":"Throwaway-Pass-2"}').Code + " (refused while restricted)"

Step 7 "The administrator reviews and restores the account"
$al = (Api GET admin/alerts $null $admin).Body | ConvertFrom-Json
"     alerts seen by the admin: " + (($al | ForEach-Object { $_.level + " (" + [math]::Round($_.riskScore, 1) + ")" }) -join ", ")
"     restore -> " + (Api POST "admin/users/2/restore" $null $admin).Body
$emp = Token "emp1" "Throwaway-Pass-2"
"     emp1 logs in again -> " + $(if ($emp) { "success" } else { "failed" })
State

Step 8 "After the restore, emp1 tries to give itself the ADMIN role"
"     self-promotion -> HTTP " + (Api PUT "admin/users/2/role" '{"role":"ADMIN"}' $emp).Code + " (forbidden; enforced on the server)"
State

Step 9 "Audit trail (what the administrator can inspect)"
Db "SELECT action, count(*) FROM audit_logs GROUP BY action ORDER BY action" | ForEach-Object { "     " + $_ }
"     email audit: " + (Db "SELECT action FROM audit_logs WHERE action LIKE 'EMAIL_%'")

"`n=== Done ==="
"Notes: the typing windows are pre-selected demo vectors from a CMU stand-in model and the host windows are"
"hand-written, so this shows behaviour and wiring, not detection accuracy. Risk values are uncalibrated."
