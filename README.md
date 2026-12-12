# Quantum-Enhanced Continuous Authentication, Intrusion Detection and Privilege Escalation Prevention

A **simulation-based** security system for a shared computing environment. It combines typing-based
continuous authentication, role-based access control (RBAC), host intrusion detection, event
correlation with automated response, and an administrator dashboard.

Nothing in this project touches real operating-system privileges. It is a research prototype, not a
production product. All state (accounts, events, alerts, audit log) is kept in PostgreSQL; the ML
service only performs stateless inference and model training.

> **Status: working local research prototype.** The end-to-end flow runs on one development machine
> (register/login, RBAC, typing scoring, host scoring, risk correlation, restrict/restore, audit).
> It has not been hardened, load-tested, or calibrated.

## Honest limitations

Read these before interpreting any result or score:

- **Typing data is fixed-text.** Training uses the CMU Keystroke Dynamics Benchmark (one password
  typed many times per subject), not free-text continuous typing. "Continuous" is approximated by
  requiring consecutive failed windows.
- **Application users use CMU stand-in models** until real browser enrolment is trained. Real
  enrolment is implemented, but a model only activates after the user has >= 40 samples **and** at
  least three other users each have >= 40 samples (they become the impostor pool). Until then the
  labelled CMU stand-in model keeps the demo working.
- **Host data is synthetic.** The host detector is trained on windows from this project's own
  generator (`ml-service/host_detection/event_generator.py`). Its scores demonstrate wiring, not
  real-world detection. The host agent is simulated by an administrator calling the API.
- **No network detector yet.** The CICIDS2017 work was exploration only; the `network_events`
  table and network module are not built.
- **`REAUTHENTICATE` is alert-only.** It is recorded but does not force a re-authentication
  challenge. Only `RESTRICT` changes account/session state.
- **Risk values, windows and thresholds are uncalibrated design values** (e.g. permission denied
  25, privilege escalation attempt 40, typing mismatch 40, host intrusion 35, retrain password
  failure 25). They have not been tuned against real traffic.
- **Quantum results are exact classical simulation of 4-8 qubits.** Timings say nothing about
  quantum hardware. See [`documentation/research/results.md`](documentation/research/results.md).
- **Email** was tested only against a local test SMTP server and its failure path. The browser
  treats the first 10 accepted enrolment attempts as practice client-side only; a client that
  bypasses the page can still submit samples immediately.

## Architecture at a glance

| Component | Technology | Port | Role |
|---|---|---|---|
| Dashboard | React 19, Vite 8, Tailwind, Recharts | 5173 | Admin UI; token kept in memory only |
| Backend | Java 21, Spring Boot 4.2.0, Spring Security | 8081 | Accounts, sessions, RBAC, event store, correlation, email |
| ML service | Python 3.12, FastAPI | 8000 | Stateless typing and host scoring + enrolment training |
| Database | PostgreSQL | 5432 | All state, including the append-only audit log |
| Test mail server | aiosmtpd (development only) | 1025 | Optional; receives admin alert emails during tests |

**Port 8080 belongs to an unrelated Oracle database on the development machine.** The backend uses
**8081**. Never bind anything to 8080.

See [`documentation/architecture/architecture.md`](documentation/architecture/architecture.md) for
trust boundaries, the data model, correlation rules and the full endpoint list.

## Prerequisites

Versions verified in the reference environment:

- **Java 21** (Temurin `21.0.13.1`; `start-backend.ps1` sets `JAVA_HOME` to
  `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`).
- **Spring Boot 4.2.0** (defined in `backend-java/pom.xml`).
- **Python 3.12** (reference `3.12.10`). The helper scripts expect a virtual environment at
  `C:\venvs\qss`; adjust the scripts if yours differs.
- **Node.js 24 / npm 11** (reference Node `24.11.0`, npm `11.6.1`; Vite `8.4.0`).
- **PostgreSQL** on port 5432 (reference server 19.0; client `psql` 18.0). Database `qss_db`,
  role `qss_app`.
- `psql` and `curl.exe` on `PATH`: the PowerShell test scripts use both.
- Windows PowerShell 5.1 (the scripts are written for it).

## One-time setup

Run all commands from the repository root unless stated otherwise.

### 1. Python virtual environment and ML dependencies

```powershell
python -m venv C:\venvs\qss
C:\venvs\qss\Scripts\python.exe -m pip install --upgrade pip
C:\venvs\qss\Scripts\python.exe -m pip install -r ml-service\requirements.txt
```

### 2. Frontend dependencies

```powershell
cd frontend
npm install
cd ..
```

### 3. Database role and database

Connect as a PostgreSQL superuser (the `qss_app` role cannot create databases):

```sql
CREATE ROLE qss_app LOGIN PASSWORD '<strong-password>';
CREATE DATABASE qss_db OWNER qss_app;
```

Set the same password as `DB_PASSWORD` in `.env` (next step).

### 4. Apply the schema

Either apply the migrations **in order**:

```powershell
$env:PGPASSWORD = '<strong-password>'
Get-ChildItem database\migrations\V*.sql | Sort-Object Name | ForEach-Object {
    psql -U qss_app -d qss_db -h localhost -v ON_ERROR_STOP=1 -f $_.FullName
}
```

or apply the consolidated, generated script (equivalent to V001..V008 in order):

```powershell
psql -U qss_app -d qss_db -h localhost -v ON_ERROR_STOP=1 -f database\schema.sql
```

`database/schema.sql` is generated from the migrations and must be kept in sync with them. Do not
edit it independently.

### 5. Configuration: `.env`

```powershell
Copy-Item .env.example .env
```

Edit `.env` (never commit it):

```ini
DB_HOST=localhost
DB_PORT=5432
DB_NAME=qss_db
DB_USER=qss_app
DB_PASSWORD=<strong-password>
ML_INTERNAL_KEY=<long-random-shared-secret>
```

`ML_INTERNAL_KEY` is the shared key between the backend and the ML service. The ML service refuses
to start serving without it.

### 6. Model and dataset artefacts (gitignored)

`datasets/*` and `models/*` are not committed. To reproduce the demo artefacts:

1. Place the CMU Keystroke Dynamics Benchmark CSV at
   `datasets/keystroke/DSL-StrongPasswordData.csv`.
2. Train the labelled demo stand-in for app user `emp1` and select deterministic demo windows:

```powershell
C:\venvs\qss\Scripts\python.exe ml-service\authentication\train_demo_user.py emp1 s002
C:\venvs\qss\Scripts\python.exe ml-service\authentication\make_demo_vectors.py emp1 s002
```

3. Train the host models on the synthetic generator:

```powershell
C:\venvs\qss\Scripts\python.exe ml-service\host_detection\train_host.py
```

These scripts write to `models/authentication/v1/emp1`, `models/host/v1` and
`datasets/keystroke/demo_vectors.json`, which the demo and scripts expect.

## Start the services (in this order)

PostgreSQL must be running first. Then **ML service -> backend -> frontend**.

```powershell
# 0) Check that the ports are free and identify any current owners
Get-NetTCPConnection -State Listen -LocalPort 8000,8081,5173 -ErrorAction SilentlyContinue |
    Select-Object LocalPort, OwningProcess

# 1) ML service on http://localhost:8000 (loads .env, activates C:\venvs\qss)
.\scripts\start-ml.ps1

# 2) Backend on http://localhost:8081 (loads .env, uses Java 21, runs mvnw spring-boot:run)
.\scripts\start-backend.ps1

# 3) Dashboard on http://localhost:5173
cd frontend
npm run dev
```

Health checks:

```powershell
# Backend, which also reports the ML link
Invoke-RestMethod http://localhost:8081/api/health

# Everything that does not need a running server, plus the live health checks
.\scripts\verify-all.ps1
```

Only stop the process that owns port 8000 (Python/uvicorn) or port 8081 (Java). Do **not** stop the
process on 8080.

## Tests, checks and the demo

### Automated suites (no running services required)

```powershell
# Python
C:\venvs\qss\Scripts\python.exe -m pytest tests -q

# Frontend unit tests and production build
cd frontend
npx vitest run
npm run build
cd ..

# Selected Java unit tests (quote the property so PowerShell keeps the comma list)
cd backend-java
.\mvnw.cmd "-Dtest=RiskCalculatorTest,BehaviourServiceTest,HostEventRequestTest,EnrolmentPolicyTest,PasswordCheckTest,PasswordVerificationTest,EnrolmentTrainRequestTest" test
cd ..
```

### End-to-end PowerShell scripts (backend + ML service must be running)

> **Data warning.** `test-enrolment.ps1` and `demo.ps1` **TRUNCATE the development tables**
> (users, sessions, events, alerts, audit, enrolment data). Run them only on throwaway local data.
> The other scripts add throwaway accounts/events; for a clean, deterministic run, reset the
> development data first (the demo does this automatically).

| Script | What it exercises | Wipes data? |
|---|---|---|
| `.\scripts\verify-all.ps1` | pytest, vitest, frontend build, ML health, backend->ML health | No |
| `.\scripts\test-login.ps1` | Login success/failure, generic errors, lockout after repeated failures, logout | No |
| `.\scripts\test-rbac.ps1` | Admin-only user listing; employee denied; no password hashes in responses | No |
| `.\scripts\test-escalation.ps1` | Self-promotion, role changes, guest restrictions, immediate effect, invalid roles/users | No |
| `.\scripts\test-correlation.ps1` | Risk accumulation from repeated RBAC denials and the resulting alerts | No |
| `.\scripts\test-restriction.ps1` | Drive a user to RESTRICT, session/login effects, restore rules and recovery | No |
| `.\scripts\test-dashboard.ps1` | Dashboard access control and summary payload | No |
| `.\scripts\test-behaviour.ps1` | Typing windows (genuine/impostor), consecutive failures, RBAC denial, alerts | No |
| `.\scripts\test-host.ps1` | Host event ingest (permission, validation, unknown user), flagged windows, correlation | No |
| `.\scripts\test-audit.ps1` | Audit endpoint access control, audit rows, `/auth/me` permissions | No |
| `.\scripts\test-enrolment.ps1` | Real-enrolment gates, impostor minimum, training, 200-sample cap, live scoring | **Yes** |
| `.\scripts\test-retrain-lockout.ps1` | Retrain password gate shares login lockout; audited, no password text stored | No |
| `.\scripts\demo.ps1` | Full flow: typing, RBAC, host, correlation, restrict/restore, audit | **Yes** |

Example:

```powershell
.\scripts\test-enrolment.ps1
.\scripts\demo.ps1
```

Real results from the latest run are recorded in
[`documentation/testing/test-report.md`](documentation/testing/test-report.md).

## Project tree

```
Quantum-Security-System/
├─ backend-java/                 Spring Boot API (Java 21, port 8081)
│  ├─ src/main/java/com/security/  auth, behaviour, correlation, hostids, rbac, admin, events
│  ├─ src/test/java/com/security/  unit tests
│  ├─ src/main/resources/application.properties
│  ├─ pom.xml
│  └─ mvnw, mvnw.cmd
├─ frontend/                     React + Vite dashboard (port 5173)
│  ├─ src/auth/                  AuthContext
│  ├─ src/dashboard/             nav, alerts, stats (+ tests)
│  ├─ src/pages/                 Home, Login, Users, Alerts, Audit, Overview, Health, Enrolment, TypingCapture
│  ├─ src/typing/                keystroke capture + enrolment helpers (+ tests)
│  ├─ package.json
│  └─ vite.config.js
├─ ml-service/                   FastAPI inference + training (port 8000)
│  ├─ api/main.py
│  ├─ authentication/            CMU preprocessing, QSVC, enrolment training, model store
│  ├─ host_detection/            synthetic generator, training, serving
│  ├─ network_detection/         CICIDS exploration only (detector not built)
│  ├─ common/                    environment and results-report helpers
│  └─ requirements.txt
├─ database/
│  ├─ migrations/                V001..V008 (plain SQL)
│  └─ schema.sql                 consolidated script generated from the migrations
├─ models/                       (gitignored) authentication/v1,v2, host/v1
├─ datasets/                     (gitignored) keystroke, host, network
├─ documentation/
│  ├─ architecture/architecture.md
│  ├─ research/results.md
│  ├─ testing/test-report.md
│  └─ diagrams/
├─ scripts/                      PowerShell start/test/demo helpers
├─ tests/                        pytest suite
├─ .env.example
└─ README.md
```

## Documentation

- [System architecture](documentation/architecture/architecture.md) - trust boundaries, data model,
  correlation and response, endpoints, limitations.
- [Research results](documentation/research/results.md) - typing (CMU) and synthetic host results,
  with methodology and limitations.
- [Test report](documentation/testing/test-report.md) - commands, dates and real pass/fail results.

## Security notes

- Secrets live in `.env` (gitignored). Never commit `.env` and never paste its contents into logs,
  issues or chat.
- Test credentials in `scripts/` are throwaway local accounts only.
- Session tokens are random 32-byte values; only their SHA-256 is stored. Passwords use BCrypt
  cost 12. The audit log is append-only (a trigger rejects updates and deletes).
