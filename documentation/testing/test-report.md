# Test report

All results below were produced by running the commands in this document. Nothing is copied from
another report.

- **Date of run:** 2026-12-13
- **Host:** Windows, PowerShell 5.1
- **Java:** Temurin 21.0.13.1; **Spring Boot:** 4.2.0
- **Python:** 3.12.10 (virtual environment `C:\venvs\qss`)
- **Node/npm:** 24.11.0 / 11.6.1; **Vite:** 8.4.0; **Vitest:** 5.1.2
- **PostgreSQL:** server 19.0 (`psql` client 18.0), database `qss_db`, role `qss_app`
- **Services for end-to-end scripts:** freshly started ML service on :8000 and backend on :8081
  (new processes: ML pid 21264, backend pid 35880). Port 8080 was not touched.

> **Data warning:** this run used throwaway local development data. `test-enrolment.ps1` and
> `demo.ps1` truncate the development tables. `test-host.ps1` and `test-audit.ps1` do not wipe, so the
> development data was reset with the same `TRUNCATE` statement before each of those two runs to get
> a clean, meaningful result.

## Summary

| # | Check | Command | Result | Exit |
|---|---|---|---|---|
| 1 | Python unit tests | `C:\venvs\qss\Scripts\python.exe -m pytest tests -q` | **26 passed, 0 failed** | 0 |
| 2 | Frontend unit tests | `npx vitest run` (in `frontend/`) | **5 files, 28 tests passed, 0 failed** | 0 |
| 3 | Frontend production build | `npm run build` (in `frontend/`) | **success** (chunk-size warning only) | 0 |
| 4 | Selected Java unit tests | `.\mvnw.cmd "-Dtest=...7 classes..." test` | **31 run, 0 failures, 0 errors, 0 skipped** | 0 |
| 5 | Enrolment end-to-end | `.\scripts\test-enrolment.ps1` | **26 passed, 0 failed** (wipes data) | 0 |
| 6 | Retrain lockout | `.\scripts\test-retrain-lockout.ps1` | **10 passed, 0 failed** | 0 |
| 7 | Behaviour / correlation | `.\scripts\test-behaviour.ps1` | informational, expected states observed | 0 |
| 8 | Host intrusion | `.\scripts\test-host.ps1` | informational, expected states observed | 0 |
| 9 | Audit + permissions | `.\scripts\test-audit.ps1` | informational, expected states observed | 0 |
| 10 | Full demo | `.\scripts\demo.ps1` | all steps as expected (wipes data) | 0 |

## 1. Python tests (pytest)

- **Command:** `C:\venvs\qss\Scripts\python.exe -m pytest tests -q`
- **Date:** 2026-12-13
- **Result:** `26 passed in 27.29s`

```
..........................                                               [100%]
26 passed in 27.29s
```

## 2. Frontend tests (Vitest)

- **Command:** `npx vitest run` (working directory `frontend/`)
- **Date:** 2026-12-13 (started 00:22:36)
- **Result:** 5 test files passed, 28 tests passed, 0 failed.

```
 Test Files  5 passed (5)
      Tests  28 passed (28)
   Start at  00:22:36
   Duration  1.07s
```

## 3. Frontend production build

- **Command:** `npm run build` (working directory `frontend/`)
- **Date:** 2026-12-13
- **Result:** success. 638 modules transformed; `dist/index.html`, `dist/assets/*.css`, and
  `dist/assets/*.js` emitted. One non-fatal warning: the JS chunk is 700.28 kB (gzip 206.89 kB),
  above Vite's 500 kB advisory limit. The build itself succeeded.

```
✓ 638 modules transformed.
dist/index.html                   0.45 kB │ gzip:   0.29 kB
dist/assets/index-D0H9gRTp.css   15.29 kB │ gzip:   3.85 kB
dist/assets/index-DplawiiN.js   700.28 kB │ gzip: 206.89 kB
(!) Some chunks are larger than 500 kB after minification. ...
✓ built in 1.13s
```

## 4. Selected Java unit tests (Maven)

- **Command:** `.\mvnw.cmd "-Dtest=RiskCalculatorTest,BehaviourServiceTest,HostEventRequestTest,EnrolmentPolicyTest,PasswordCheckTest,PasswordVerificationTest,EnrolmentTrainRequestTest" test`
  (working directory `backend-java/`)
- **Date:** 2026-12-13, finished `2026-12-13T00:23:13+05:30`
- **Result:** `Tests run: 31, Failures: 0, Errors: 0, Skipped: 0`; `BUILD SUCCESS` in 17.532 s.

| Test class | Tests |
|---|---|
| `PasswordCheckTest` | 4 |
| `PasswordVerificationTest` | 5 |
| `BehaviourServiceTest` | 4 |
| `EnrolmentPolicyTest` | 5 |
| `EnrolmentTrainRequestTest` | 1 |
| `RiskCalculatorTest` | 10 |
| `HostEventRequestTest` | 2 |
| **Total** | **31** |

## 5. Enrolment end-to-end (`test-enrolment.ps1`)

- **Command:** `.\scripts\test-enrolment.ps1`
- **Date:** 2026-12-13 00:35:34
- **Data:** **Wipes development data** (script states this).
- **Result:** **26 PASS, 0 FAIL**, exit 0.

Observed highlights:

- Input: no token 401; wrong number of feature values 400.
- Gate: retrain without password refused; wrong password 403 + `MODEL_RETRAIN_DENIED` audit row;
  training refused with 409 and a `0/40` reason.
- Impostor gate: 45 own samples -> `INSUFFICIENT_IMPOSTORS`; still refused with only 2 other users;
  allowed once the third other user enrolled; status `ACTIVE`, threshold `0.975`.
- Model written to `models/authentication/v2/enr1`; metadata says no CMU data
  (genuine=45, impostor=135).
- Sample cap: 200 samples stored for `enr2`; the 201st is refused with 409 and older samples remain.
- Live scoring with the new model: genuine windows matched 10/10; stranger windows rejected 10/10;
  3 typing-mismatch events recorded.
- A user with no model gets 409.

## 6. Retrain lockout (`test-retrain-lockout.ps1`)

- **Command:** `.\scripts\test-retrain-lockout.ps1`
- **Date:** 2026-12-13 00:36:09
- **Data:** adds one throwaway user (`lock67788`); does not wipe.
- **Result:** **10 PASS, 0 FAIL**, exit 0.

Observed: five wrong passwords each 403; account locked; correct password refused while locked (403);
fresh login refused (401); six `MODEL_RETRAIN_DENIED` audit rows; one `ACCOUNT_LOCKED` audit row; five
`RETRAIN_PASSWORD_FAILED` security events with `AUTH_ML`/`MEDIUM`/25; no password text in audit
details or security events.

## 7. Behaviour / correlation (`test-behaviour.ps1`)

- **Command:** `.\scripts\test-behaviour.ps1`
- **Date:** 2026-12-13 00:36:24
- **Data:** does not wipe. It ran on data left by the retrain-lockout test, so event totals include
  that test's `RETRAIN_PASSWORD_FAILED` rows.
- **Result:** informational script (no PASS/FAIL assertions), exit 0.

Observed sequence:

- Input checks: no token 401; wrong feature count 400.
- 5 genuine windows: HTTP `202 202 202 202 202`.
- 3 impostor windows (first consecutive failures): HTTP 202s; `BEHAVIOUR_MISMATCH:4`
  (cumulative) and `RETRAIN_PASSWORD_FAILED:6` (left over); alerts
  `WARNING  REAUTHENTICATE  WARNING  WARNING`.
- 3 more impostor windows: another `REAUTHENTICATE` alert.
- Employee `GET /users`: 403; a `RESTRICT` alert was raised and `emp1` became `RESTRICTED`.
- Totals at that point: authentication windows matched `false:16`, `true:15`; events
  `BEHAVIOUR_MISMATCH:5`, `PERMISSION_DENIED:1`, `RETRAIN_PASSWORD_FAILED:6`.

## 8. Host intrusion (`test-host.ps1`)

- **Command:** reset development data with the demo `TRUNCATE`, then `.\scripts\test-host.ps1`
- **Date:** 2026-12-13 00:36:58
- **Data:** script itself does not wipe; data was reset manually before the run so `emp1` could log in
  fresh.
- **Result:** informational script, exit 0.

Observed:

- Access/input: no token 401; employee without `HOST_EVENT_INGEST` 403; negative count 400
  (`failedLogins: must be greater than or equal to 0`); unknown user 404.
- Host windows for `emp1`: normal `flagged=false score=0.0005`; brute-force `flagged=true
  score=0.9996`; privilege probing `flagged=true score=0.9878` (threshold `0.7751`).
- Alerts escalated `WARNING -> REAUTHENTICATE -> RESTRICT`; `emp1` ended `RESTRICTED`.
- Totals: host windows flagged `false:1`, `true:2`; events `BEHAVIOUR_MISMATCH:1`,
  `HOST_INTRUSION_SUSPECTED:2`, `PERMISSION_DENIED:1`.

## 9. Audit and permissions (`test-audit.ps1`)

- **Command:** reset development data with the demo `TRUNCATE`, then `.\scripts\test-audit.ps1`
- **Date:** 2026-12-13 00:37:15
- **Data:** script itself does not wipe; data was reset manually before the run.
- **Result:** informational script, exit 0.

Observed:

- `GET /admin/audit`: no token 401; employee 403; admin 200.
- Admin received 4 audit rows (`USER_REGISTERED` x2, `LOGIN_SUCCESS` x2).
- `/auth/me` permissions: `admin1` has 11; `emp1` has `RESOURCE_READ, RESOURCE_WRITE`.

## 10. Full demo (`demo.ps1`)

- **Command:** `.\scripts\demo.ps1`
- **Date:** 2026-12-13 00:37:26
- **Data:** **Wipes development data** (script states this).
- **Result:** all nine steps behaved as expected, exit 0.

Observed:

- `admin1` became `ADMIN`; `emp1` requested `ADMIN` but the server assigned `EMPLOYEE`.
- 5 genuine typing windows: HTTP 202, no alerts.
- 3 impostor windows: `WARNING` alert.
- Employee user-list request: 403; `REAUTHENTICATE` alert.
- Host: normal window `flagged=False score=0.0005`; failed-login burst `flagged=True score=0.9996`;
  `RESTRICT` alert, `emp1` `RESTRICTED`.
- Restricted account: old token 401; new login 401.
- Admin alerts: `RESTRICT (100.0), REAUTHENTICATE (65.0), WARNING (40.0)`; restore -> `ACTIVE`;
  `emp1` logs in again.
- Self-promotion after restore: 403.
- Audit actions: `ACCOUNT_RESTORED 1; ALERT_RAISED 4; EMAIL_FAILED 1; LOGIN_BLOCKED 1;
  LOGIN_SUCCESS 3; SESSION_RESTRICTED 1; USER_REGISTERED 2`.
- `EMAIL_FAILED`: **no local SMTP test server (aiosmtpd on 1025) was running**, so the email failure
  path was exercised instead of successful delivery.

## Appendix: database schema verification

`database/schema.sql` was generated from `database/migrations/V001..V008` and verified to be
equivalent to `qss_db`.

- `qss_app` has no `CREATEDB`/superuser rights, so the scratch database `qss_schema_check` was created
  in a **throwaway local PostgreSQL 19 cluster** under `%TEMP%\opencode` on port 55432 (no change to
  `qss_db` or the main cluster).
- `schema.sql` applied with `ON_ERROR_STOP=1` and no errors.
- Compared against `qss_db` using `information_schema`/catalog queries; all matched:
  **13 tables, 84 columns, 117 constraints, 25 indexes, 1 trigger, 1 function**.
- One cosmetic difference found and fixed first: `qss_db` stored the `audit_logs_immutable` function
  body with CRLF because the migration files are CRLF. `schema.sql` was converted to CRLF so it is
  byte-equivalent; the function hash then matched.
- The scratch database was dropped, the temporary cluster was stopped, and its directory was deleted.
  `qss_db` was only read (SELECTs against `information_schema`/catalogs).

## Not run

| Item | Reason |
|---|---|
| `.\scripts\test-login.ps1` | Not requested for this report; also expects pre-existing throwaway accounts (`admin1`, `sneaky`). |
| `.\scripts\test-rbac.ps1` | Not requested for this report. |
| `.\scripts\test-escalation.ps1` | Not requested for this report. |
| `.\scripts\test-correlation.ps1` | Not requested for this report. |
| `.\scripts\test-restriction.ps1` | Not requested for this report. |
| `.\scripts\test-dashboard.ps1` | Not requested for this report. |
| Full Maven suite / `BackendApplicationTests` | Not requested; the task specified the seven unit-test classes. A Spring-context test can require a live database/configuration. |
| `npm run lint` | Not requested. |
| Email **success** path (aiosmtpd on 1025) | Test SMTP server was not running; only the `EMAIL_FAILED` path was observed (in the demo). |
| Network intrusion detector (CICIDS2017) | Not built; no network module or `network_events` table exists. |
| Quantum-hardware validation | Not applicable; results are exact classical simulation of 4-8 qubits. |
| Real end-user typing accuracy | Not measured here; the application uses CMU stand-in models and synthetic demo vectors until real enrolment is trained. |

## NOT VERIFIED

Everything listed in "Not run" is **NOT VERIFIED** in this report. In addition, the following were
not independently verified here:

- Production hardening, concurrency/load behaviour, and long-running stability.
- Real-world detection accuracy of the typing and host models (the scripts test wiring and gates,
  not accuracy; host data is synthetic).
- Successful admin alert email delivery.
- Quantum advantage or hardware behaviour.
