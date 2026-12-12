# System architecture

Simulation-based security system for a shared computing environment: continuous typing-based
authentication, role-based access control, host and network intrusion detection, event correlation
with automated response, and an administrator dashboard. Nothing here touches real operating-system
privileges.

## 1. Components and ports

| Component | Technology | Port | Role |
|---|---|---|---|
| Dashboard | React, Vite, Tailwind, Recharts | 5173 | Admin UI; the login token is held in memory only |
| Backend | Java 21, Spring Boot 4.2.0, Spring Security | 8081 | Accounts, sessions, RBAC, event store, correlation engine, email |
| ML service | Python 3.12, FastAPI | 8000 | Stateless inference: typing authentication and host intrusion scoring |
| Database | PostgreSQL | 5432 | All state, including the append-only audit log |
| Test mail server | aiosmtpd (development only) | 1025 | Receives admin alert emails during tests |

Port 8080 is occupied by another database on the development machine, so the backend uses 8081.

```mermaid
flowchart LR
    B[Browser: React dashboard] -->|Bearer token| J[Spring Boot backend :8081]
    J -->|SQL| D[(PostgreSQL)]
    J -->|X-Internal-Key| M[FastAPI ML service :8000]
    M --> F[(Model files)]
    J -->|SMTP| S[Mail server]
    A[Typing capture in the browser] -->|21 timing values| J
    H[Host agent: simulated by an admin] -->|activity window| J
```

## 2. Trust boundaries

1. **Browser to backend.** Every request except registration, login and health needs
   `Authorization: Bearer <token>`. Tokens are 32 random bytes; only their SHA-256 is stored.
   Sessions expire after 8 hours. CSRF protection is off because no cookie authenticates a request.
2. **Backend to ML service.** The ML service refuses any request without the shared `X-Internal-Key`
   and listens on localhost. The browser never talks to it.
3. **Authorization is enforced on the server.** The dashboard hides links the user cannot use, but
   that is only a convenience. Every endpoint checks permissions (not role names) in the Spring
   Security rules.
4. **Passwords** are hashed with BCrypt (cost 12). Login failures return one generic message and
   spend the same hashing time whether or not the user exists. Five failures lock an account for 15 minutes.
5. **Secrets** live in `.env` (not in Git). The registered role is chosen by the server (the first
   account becomes ADMIN, later accounts EMPLOYEE); a role field in a request is ignored.

## 3. Data model

Migrations V001 to V008 under `database/migrations`.

| Table | Purpose |
|---|---|
| users, roles, permissions, user_roles, role_permissions | Identity and RBAC. Users are disabled, never deleted |
| sessions | Hashed tokens with status ACTIVE, RESTRICTED, REVOKED or EXPIRED |
| audit_logs | Append-only (a trigger rejects updates and deletes) |
| security_events | Common event schema: user, session, type, source module, severity, risk score, status |
| alerts | WARNING, REAUTHENTICATE or RESTRICT, raised by the correlation engine |
| authentication_logs | One row per scored typing window |
| host_events | One row per scored host activity window |
| enrolment_samples | The 21 timing values per real browser sample; never text |
| behaviour_model_status | Per-user enrolment state: samples, impostor users, threshold, source |

Not built: `network_events` (no network detector yet).

## 4. Correlation and response

Events from RBAC denials, typing mismatches and host detections share one schema. The risk score for
a user is computed over the last 15 minutes:

- Each event's points decay linearly to zero across the window.
- Repeats of the same event type count half as much each time (1, 1/2, 1/4, and so on).
- Each event type is capped at 60 points; the total is capped at 100.
- Different event types add up, so evidence from independent modules is stronger.

| Score | Response |
|---|---|
| 0-29 | Normal monitoring |
| 30-49 | WARNING alert |
| 50-69 | REAUTHENTICATE alert (recorded only; no re-authentication challenge is enforced yet) |
| 70-100 | RESTRICT: account and sessions restricted, login refused, admins emailed |

An alert is raised once per level while unresolved. The last active administrator is never
auto-restricted (the skip is audited). Only an administrator holding `ACCOUNT_RESTORE` can restore
an account, never their own. A restore revokes old sessions and resolves old evidence, so old
events cannot instantly re-trigger a restriction.

Initial risk values (design values, not calibrated): permission denied 25, privilege escalation
attempt 40, typing mismatch 40 (recorded after every 3 consecutive failed windows), host intrusion 35,
retrain password failure 25 (source module AUTH_ML).

## 5. Implemented endpoints

| Endpoint | Access |
|---|---|
| POST /api/auth/register, /login | Public |
| POST /api/auth/logout, GET /api/auth/me | Any logged-in user |
| POST /api/auth/keystrokes | Any logged-in user; returns no verdict |
| GET/POST /api/enrolment/samples | Any logged-in user; stores one sample (409 at 200 samples), returns status |
| GET /api/enrolment/status | Any logged-in user; own progress and impostor gate |
| POST /api/enrolment/train | Any logged-in user; requires the account password (403 on mismatch, audited and recorded as a RETRAIN_PASSWORD_FAILED security event), refused with 409 until the gates are met |
| GET /api/users | USER_READ |
| PUT /api/admin/users/{id}/role | ASSIGN_ROLES |
| GET /api/admin/dashboard | DASHBOARD_VIEW |
| GET /api/admin/alerts | ALERT_MANAGE |
| POST /api/admin/users/{id}/restore | ACCOUNT_RESTORE |
| GET /api/admin/audit | AUDIT_READ |
| POST /api/host/events | HOST_EVENT_INGEST |
| GET/POST /api/resources | RESOURCE_READ / RESOURCE_WRITE (simulated resources) |

ML service (internal key required): `POST /ml/authentication/predict`,
`POST /ml/authentication/train`, `POST /ml/host/predict`, `GET /ml/health`.

Real enrolment (Task 2.9) trains on the user's own browser samples with other enrolled users'
browser samples as impostors; CMU data is never mixed in. A model is only activated once the user
has at least 40 samples and at least three other users have each reached 40 samples. Until then the
labelled CMU stand-in model in `models/authentication/v1` keeps the demo working; real models are
written to `models/authentication/v2` and take precedence when present.

## 6. Known limitations

- Typing data is fixed-text (the CMU benchmark password), not free-text continuous typing.
  "Continuous" is approximated by requiring consecutive failed windows.
- Typing models for application users are demo stand-ins trained from CMU subjects until real
  enrolment is trained. Real enrolment now exists but needs three other enrolled users as impostors,
  so a fresh system falls back to the labelled stand-in model.
- The host detector is trained on synthetic windows from our own generator; its scores show wiring,
  not real-world detection. The host agent is simulated by an administrator calling the API.
- The network detector (CICIDS2017) is not built; its data was not downloaded.
- Quantum results come from exact classical simulation of 4 to 8 qubits; timings say nothing about
  quantum hardware.
- Risk values, windows and thresholds are initial design values.
- Re-authentication is recorded as an alert but not enforced. Email delivery was tested only against
  a local test server and a failure path.
- Enrolment stores at most 200 samples per user. The cap is enforced in the API without a schema change;
  older samples are never deleted, so an attacker cannot push out genuine ones.
- Retraining requires the account password and shares the login failure counter and lockout, so a stolen
  session alone cannot retrain a victim's model. A wrong retrain password also records a
  RETRAIN_PASSWORD_FAILED security event, so repeated guessing raises the user's risk score, and the
  check that trips the lock also writes the ACCOUNT_LOCKED audit row for both login and retrain. The
  trade-off is unchanged: a stolen session can also lock the victim's account by submitting five wrong
  passwords, at login or on the retrain endpoint.
- The browser treats the first 10 accepted enrolment attempts as practice and does not send them. This is
  a client-side convenience only: a client that bypasses the page can still send samples immediately.
- Dashboard sections not built: model comparison, active sessions, and email alert views.
