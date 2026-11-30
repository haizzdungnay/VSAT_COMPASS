<p align="right">
  <a href="README.md">Tiếng Việt</a> · <b>English</b>
</p>

<p align="center">
  <img src="docs/media/brand/banner-en.webp" alt="V-SAT Compass — Multi-platform V-SAT 2026 exam delivery, practice & admission prediction suite" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-v1.3.0-blue" alt="Version v1.3.0">
  <img src="https://img.shields.io/badge/Android-v0.5.0%20(Java)-green?logo=android" alt="Android v0.5.0">
  <img src="https://img.shields.io/badge/Spring%20Boot-3.5.9-brightgreen?logo=springboot" alt="Spring Boot 3.5.9">
  <img src="https://img.shields.io/badge/Web%20Admin%20%26%20CBT-React%2019.2-61dafb?logo=react" alt="React 19.2">
  <img src="https://img.shields.io/badge/Database-PostgreSQL%2017-blue?logo=postgresql" alt="PostgreSQL 17">
  <img src="https://img.shields.io/badge/License-MIT-lightgrey" alt="MIT License">
</p>

<p align="center">
  <b>Multi-platform exam simulation, adaptive practice, and university admission prediction for V-SAT 2026</b><br>
  Spring Boot 3.5.9 API · React 19 Web Admin &amp; Student CBT · Java Android Native (Offline <code>.vsa</code>, Kiosk Mode)
</p>

---

## Live Demo

<!-- TODO(user-attachments): Drag & drop vsat-compass-demo.mp4 (64s, 1.3 MB) into a GitHub Issue/PR comment box and paste the resulting https://github.com/user-attachments/assets/<uuid> URL on the blank line below so GitHub renders the native video player -->

<table>
  <tr>
    <td align="center" width="38%"><b>Web Admin · 4-Step Exam Wizard</b></td>
    <td align="center" width="38%"><b>Student CBT · Exam &amp; Admission</b></td>
    <td align="center" width="24%"><b>Android · Mobile Exam Flow</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/media/gif/exam-wizard.gif" alt="4-step exam creation wizard in Web Admin" width="100%"></td>
    <td align="center"><img src="docs/media/gif/cbt-exam.gif" alt="Student CBT exam taking, submission, and admission prediction" width="100%"></td>
    <td align="center"><img src="docs/media/gif/android-exam.gif" alt="Android Native exam taking, review, and admission flow" width="190"></td>
  </tr>
</table>

---

## Synchronized Subsystems

<table>
  <tr>
    <td valign="top" width="33%">
      <h3 align="center">Web Admin Portal</h3>
      <p align="center"><img src="docs/media/web/01-dashboard.webp" alt="Web Admin KPI Dashboard" width="100%"></p>
      <ul>
        <li>DB-backed 3D exam blueprint CRUD across all 8 V-SAT 2026 subjects</li>
        <li>4-step Exam Wizard: bank filtering, integrity audit, permutation variants &amp; publish</li>
        <li>Multi-format import (<code>.xlsx/.json/.docx/.txt</code>) with live KaTeX &amp; Audio preview</li>
        <li>Scheduled exam windows, question review queue, user management &amp; tickets</li>
      </ul>
    </td>
    <td valign="top" width="33%">
      <h3 align="center">Student CBT Portal</h3>
      <p align="center"><img src="docs/media/cbt/02-workspace.webp" alt="Student CBT Exam Workspace" width="100%"></p>
      <ul>
        <li>Full 4-part V-SAT format: True/False, 4-option MCQ, Matching A–B, Short Answer</li>
        <li>Dedicated Web Worker timer, 15s auto-save, keyboard navigation (<code>← → 1..4 F</code>)</li>
        <li>Fullscreen anti-cheat Proctoring mode &amp; pessimistic audio play lock</li>
        <li>150-point tiered scorecard + university admission matcher (Safe / Fit / Risk)</li>
      </ul>
    </td>
    <td valign="top" width="33%">
      <h3 align="center">Android Native (v0.5.0)</h3>
      <p align="center"><img src="docs/media/android/05-result.webp" alt="Android Exam Result and Weak Topics" width="180"></p>
      <ul>
        <li>Backend-first content with 5 local JSON fallback packs &amp; AES-128-GCM <code>.vsa</code> encryption</li>
        <li>Media3 ExoPlayer offline audio playback &amp; WorkManager sync queue with 4xx DLQ</li>
        <li>Kiosk mode via <code>startLockTask()</code> for proctored exam sessions</li>
        <li>Server-side re-scoring against V-SAT 2026 <code>ScoringProfile</code> on submit</li>
      </ul>
    </td>
  </tr>
</table>

---

## Screen Gallery

### Web Admin (`web-admin/`)

<table>
  <tr>
    <td width="50%"><img src="docs/media/web/02-exams.webp" alt="V-SAT 2026 Exam List" width="100%"></td>
    <td width="50%"><img src="docs/media/web/03-wizard-step1.webp" alt="ExamWizard Step 1 - Metadata and Scoring Profile" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Exam Repository &amp; Subject Filtering</sub></td>
    <td align="center"><sub>ExamWizard Step 1 — General Info &amp; Scoring Profile</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/04-wizard-preview.webp" alt="ExamWizard Step 3 - WYSIWYG Preview and Integrity Audit" width="100%"></td>
    <td width="50%"><img src="docs/media/web/05-blueprints.webp" alt="3D Exam Blueprint Matrix" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>ExamWizard Step 3 — WYSIWYG Preview &amp; Integrity Checks</sub></td>
    <td align="center"><sub>3D Exam Blueprints (25 Questions · 150 Raw Points)</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/06-question-bank.webp" alt="Question Bank with KaTeX rendering" width="100%"></td>
    <td width="50%"><img src="docs/media/web/07-import.webp" alt="Multi-format Question Import Excel JSON Word TXT" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Question Bank — KaTeX Rendering &amp; Approval Status</sub></td>
    <td align="center"><sub>Multi-format Import (<code>.xlsx / .json / .docx / .txt</code>)</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/08-settings.webp" alt="Scoring Profile and Proctoring Settings" width="100%"></td>
    <td width="50%"><img src="docs/media/cbt/01-lobby.webp" alt="Student CBT Lobby and 4-Part V-SAT Structure" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Scoring Rules &amp; Proctoring Thresholds</sub></td>
    <td align="center"><sub>CBT Lobby — 4-Part Structure &amp; Public Exams</sub></td>
  </tr>
</table>

### Student CBT &amp; Admission Engine (`web-admin/`)

<table>
  <tr>
    <td width="50%"><img src="docs/media/cbt/03-submit-confirm.webp" alt="CBT Submit Confirmation Modal" width="100%"></td>
    <td width="50%"><img src="docs/media/cbt/04-admission.webp" alt="University Admission Matching Engine" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Submit Confirmation with Answered Count</sub></td>
    <td align="center"><sub>Admission Matching Engine (Safe / Fit / Risk)</sub></td>
  </tr>
</table>

### Android Native (`app/` — `v0.5.0`)

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/media/android/01-exam-list.webp" alt="Android - Exam Repository" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/02-exam-detail.webp" alt="Android - Exam Detail" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/03-exam-session.webp" alt="Android - Exam Session" width="210"></td>
  </tr>
  <tr>
    <td align="center"><sub>Exam Bank &amp; Offline Download</sub></td>
    <td align="center"><sub>Exam Details &amp; Entry CTA</sub></td>
    <td align="center"><sub>Live Exam Session &amp; Sync Indicator</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/media/android/04-question-grid.webp" alt="Android - Question Navigator Grid" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/05-result.webp" alt="Android - Score Breakdown and Weak Topics" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/06-review.webp" alt="Android - Detailed Answer Review" width="210"></td>
  </tr>
  <tr>
    <td align="center"><sub>Question Grid &amp; Submission</sub></td>
    <td align="center"><sub>Score Ring &amp; Weak-Topic Detection</sub></td>
    <td align="center"><sub>Step-by-Step Explanations</sub></td>
  </tr>
</table>

---

## System Architecture

```mermaid
flowchart LR
  AND["Android App<br>(Java · Offline .vsa AES-128-GCM · Kiosk)"] -->|REST + JWT| API["Spring Boot 3.5.9 API<br>(v1.3.0)"]
  WEB["Web Admin & Student CBT<br>(React 19 · Vite 8 · KaTeX)"] -->|REST + JWT| API
  API --> PG[("PostgreSQL 17<br>Flyway V0..V18 · 32+ tables")]
  API --> RD[("Redis 7<br>LRU Cache")]
  AND -.->|Offline fallback| PACKS["5 Local JSON Packs<br>+ WorkManager Sync DLQ"]
```

### Hybrid Exam Processing Flow

```mermaid
sequenceDiagram
  autonumber
  actor U as Candidate (Android / Web CBT)
  participant C as Client (Timer & Local Map)
  participant API as Spring Boot API
  participant DB as PostgreSQL 17

  U->>API: POST /auth/login (JWT)
  U->>API: GET /exams (PUBLISHED + FREE)
  U->>API: POST /sessions/start
  API->>DB: Create session + orderedQuestionIds
  API-->>C: sessionId + orderedQuestionIds
  loop Per-question fetch (answer keys stripped)
    C->>API: GET /sessions/{id}/questions/{qId}
    API-->>C: Question payload + Audio URL
  end
  Note over C: On-device CountDownTimer & answer buffer<br/>(Web 15s auto-save / Android offline queue)
  U->>C: Submit Exam
  C->>API: POST /sessions/{id}/client-submit
  API->>DB: Authoritative re-scoring via V-SAT 2026 ScoringProfile
  API-->>U: Official Score + Answer Keys + Explanations
```

---

## Quick Start

### 1. Full Stack via Docker (Recommended)

```bash
cp .env.prod.example .env.prod
# Fill POSTGRES_PASSWORD, JWT_SECRET, REDIS_PASSWORD...
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

### 2. Run Components Locally

<details open>
<summary><b>Backend API (Spring Boot 3.5.9 · Java 17)</b></summary>

```bash
cd VSAT/vsat-compass-api
cp .env.example .env
# Configure DATABASE_URL (PostgreSQL 17 / Neon), DATABASE_USERNAME, DATABASE_PASSWORD, JWT_SECRET
./gradlew bootRun          # Windows: gradlew.bat bootRun
```

- Default API URL: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/api/v1/swagger-ui.html`
- Manual initial schema (when not bootstrapping via Flyway): run `VSAT/vsat_database_schema.sql` against PostgreSQL 17 / Neon SQL Editor.

</details>

<details>
<summary><b>Web Admin &amp; Student CBT (React 19 · Vite 8)</b></summary>

```bash
cd web-admin
npm install
npm run dev                # http://localhost:5173
```

</details>

<details>
<summary><b>Android App (Java 11 · Android SDK 28–36)</b></summary>

1. Open `VSAT_COMPASS/` in **Android Studio Hedgehog+**.
2. Sync Gradle and run `:app` on an Emulator or physical device (Android 9+).
3. Both `debug` and `release` target the public backend by default (`USE_LOCAL_BACKEND = false`); toggle in `app/build.gradle.kts` for local/LAN testing.

</details>

---

## Seed Demo Accounts

> **Security notice:** Seed credentials below are strictly for local development and staging. Rotate all passwords before production deployment.

| Email | Password | Role | Primary Capabilities |
|-------|----------|------|----------------------|
| `student@vsat.com` | `Student@123` | `STUDENT` | Take CBT/Android exams, inspect scorecards, admission matcher, submit tickets |
| `collab@vsat.com` | `Admin@123` | `COLLABORATOR` | Author questions, edit drafts, submit for review |
| `content@vsat.com` | `Admin@123` | `CONTENT_ADMIN` | Manage exams, blueprints, schedules, approve questions |
| `admin@vsat.com` | `Admin@123` | `SUPER_ADMIN` | Full administrative control, user &amp; system settings |

---

## Tech Stack

| Layer | Technologies &amp; Versions |
|-------|-----------------------------|
| **Backend API (`VSAT/vsat-compass-api/`)** | Java 17 · Spring Boot 3.5.9 · Spring Security + JWT (`jjwt 0.12.5`) · PostgreSQL 17 · Flyway (`V0..V18`) · Redis 7 (LRU) · Apache POI 5.3.0 · Lombok + MapStruct · springdoc OpenAPI 2.5.0 · Gradle 8.7 |
| **Web Admin &amp; CBT (`web-admin/`)** | React 19.2.8 · TypeScript ~6.0.2 · Vite 8.3.0 · Tailwind CSS 3.4.19 · KaTeX 0.19.0 · Oxlint 1.81.0 |
| **Android Native (`app/`)** | Java 11 · Android SDK 36 (minSdk 28) · Retrofit 2.11.0 · OkHttp 4.12.0 · Gson 2.11.0 · Glide 4.16.0 · Media3 ExoPlayer · WorkManager · Jetpack Navigation 2.8.5 / Lifecycle 2.8.7 · Material Components 1.13.0 |
| **Infra &amp; QA** | Multi-stage Docker · Render.com (Singapore) · Neon Serverless PostgreSQL (`ap-southeast-1`) · Clean-Room Acceptance Harness (`acceptance-harness/`) · Automated CDP UI Verification |

---

## Quality &amp; Verification Metrics

| Category | Verified Status (`v1.3.0` / `android/v0.5.0`) | Notes |
|----------|-------------------------------------------------|-------|
| Backend Unit Tests | **402 / 402 passed** (100%) | 35 suites (JUnit 5 + Mockito + Spring Security Test) |
| Android Unit Tests | **280 / 280 passed** (100%) | 48 suites (Robolectric + JVM unit tests) |
| Clean-Room Acceptance Checks | **170 / 170 passed** (100%) | `acceptance-harness/` (includes 44 `vsat-format` checks) |
| Manual UI Cases (Automated CDP) | **5 / 5 passed** (100%) | `scripts/verify-vsat-manual-ui.mjs` (`VF-D07`, `VF-E05`, `VF-G01..G03`) |
| Web Admin / CBT Build &amp; Lint | **PASS · 0 errors / 0 warnings** | `tsc -b && vite build` + Oxlint |
| Database &amp; Migrations | **V0 → V18** (19 migrations) | 32+ tables, 20 custom ENUM types, 8 V-SAT subjects, `exam_sections`, `scoring_profiles` |
| Local Offline Exam Packs | **5 standardized packs** | Math Basic/Advanced, English Basic/Advanced, Physics |

<details>
<summary><b>Verification Commands (Backend, Android, Web, Acceptance Harness)</b></summary>

```bash
# 1. Backend API Tests (402 tests)
cd VSAT/vsat-compass-api && ./gradlew test --no-daemon

# 2. Android Unit Tests (280 tests)
./gradlew testDebugUnitTest --no-daemon

# 3. Web Admin / CBT Lint & Build
cd web-admin && npm run lint && npm run build

# 4. Clean-Room Acceptance Harness & Automated UI Verification (170 + 5 checks)
node acceptance-harness/run-all.mjs
node scripts/verify-vsat-manual-ui.mjs
```

</details>

---

## Technical Reference (Expandable)

<details>
<summary><b>1. API Modules (v1.3.0 — 19 Implemented Modules)</b></summary>

| Module | Base Path | Key Endpoints | Status |
|--------|-----------|---------------|--------|
| Auth | `/auth` | register, login, refresh, logout, getMe, updateProfile, changePassword | ✅ Done |
| Session Engine | `/sessions` | start (`orderedQuestionIds`), client-submit, server-submit, get-question, answer-keys | ✅ Done |
| Session Answers | `/sessions/{id}/answers` | per-question save, state recovery, delete saved answer | ✅ Done |
| Audio Plays | `/sessions/{id}/audio-plays` | playback counter with `PESSIMISTIC_WRITE` lock, 409 cap at `maxPlays` | ✅ Done |
| Subjects (Public) | `/subjects` | 8 V-SAT subjects (`MATH`, `ENG`, `PHY`, `CHEM`, `BIO`, `HIS`, `GEO`, `LIT`), topics | ✅ Done |
| Questions (Collaborator) | `/collaborator/questions` | author, list, inspect, update, submit for review | ✅ Done |
| Questions (Admin) | `/admin/questions` | review queue by status, matrix picker, approve, request revision, reject | ✅ Done |
| Blueprints (Admin) | `/admin/blueprints` | DB-backed 3D blueprint CRUD, 409 delete guard while in use, cache eviction | ✅ Done |
| Scoring Profiles (Admin) | `/admin/scoring-profiles` | active `ScoringProfile` catalog for ExamWizard &amp; dynamic grading | ✅ Done |
| Schedules / Windows | `/admin/exam-windows` | exam window &amp; room management, candidate counts, open/close window | ✅ Done |
| Exams (Admin) | `/admin/exams` | metadata CRUD, composition add/remove/reorder, publish + `exam_sections`, lockVersion 409 | ✅ Done |
| Exams (Public) | `/exams` | `PUBLISHED` + `FREE` catalog, leak-proof 404 detail guard | ✅ Done |
| Student Stats | `/my-stats` | subject analytics (`/topics`), weak-topic detection (`/weak-topics`) | ✅ Done |
| Admissions | `/admissions` | university cutoff lookup, admission prediction (`SAFE` / `FIT` / `RISK`) | ✅ Done |
| Tickets | `/tickets` &amp; `/admin/tickets` | candidate issue reporting, admin triage &amp; status updates | ✅ Done |
| Dashboard | `/admin/stats` | real-time KPI aggregation | ✅ Done |
| User Management | `/admin/users` | user listing, role assignment, lock/unlock account | ✅ Done |
| Multi-format Import | `/admin/questions/import` | `.xlsx`, `.json`, `.docx`, `.txt` ingestion with KaTeX &amp; audio preview | ✅ Done |
| Question Groups | `/admin/questions` | reading passages &amp; shared audio question groups | ✅ Done |

</details>

<details>
<summary><b>2. Android — Backend Dependency Map, Local Packs, Sync Labels &amp; Release v0.5.0</b></summary>

### Execution Mode (`CLIENT_SIDE_EXAM_PROCESSING = true`, `USE_BACKEND_EXAM_CONTENT = true`)
- Authentication, profiles, exam catalog/details, and per-question content prioritize the backend (`orderedQuestionIds` from `POST /sessions/start`).
- On-device `CountDownTimer` and answer buffer keep exams smooth under flaky networks; encrypted `.vsa` offline packages (`AES-128-GCM`) queue via `WorkManager` (permanent `4xx` errors move to DLQ).
- On submission (`POST /sessions/{sessionId}/client-submit`), **the server re-scores every response** using the V-SAT 2026 `ScoringProfile`.

### API Dependency Map
- **Required backend:** `POST /auth/login`, `POST /auth/register`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me`
- **Optional (non-blocking during exam):** `POST /sessions/start`, `POST /sessions/{id}/client-submit`, `GET /sessions/{id}/questions/{qId}`, `GET /sessions/{id}/answer-keys`, `GET /exams`, `GET /exams/{id}`
- **Not required to preserve offline flow:** `POST /sessions/{id}/answers`, `POST /sessions/{id}/submit`

### Local Fallback Packs (`app/src/main/assets/sample_*.json`)
Auto-discovered by `LocalExamDataSource` (include `explanation` per question for Review mode):
- `sample_math_exam.json` — Basic Math (50 questions, 90 min)
- `sample_math_exam_2.json` — Advanced Math (30 questions, 60 min)
- `sample_english_exam.json` — Basic English (8 questions, 20 min)
- `sample_english_exam_2.json` — Advanced English (30 questions, 45 min)
- `sample_physics_exam.json` — Basic Physics (8 questions, 20 min)

### Sync Status Labels &amp; Dev Tools
- `Sync: local-only`: strictly local run without an active backend session.
- `Sync: online enabled`: backend session bootstrapped and ready for final score sync.
- **Dev Tools (debug build only):** Open `ProfileFragment` → **long-press display name** to inject 50 mock history records or wipe local history.

### Android Release (`android/v0.5.0`)
- Version: **`v0.5.0`** (`versionCode = 5`, `versionName = "0.5.0"`), R8 full shrinking + ProGuard, APK Signature Scheme v2.
- Release artifact: `app/build/outputs/apk/release/app-release.apk` (`4,375,533` bytes, ~4.17 MiB). See [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md).

</details>

<details>
<summary><b>3. Project Structure</b></summary>

```
VSAT_COMPASS/                          ← Repository root
├── app/                               ← Android App (v0.5.0, versionCode = 5)
│   └── src/main/java/com/example/v_sat_compass/
│       ├── VsatApp.java               ← Application class
│       ├── MainActivity.java          ← Bottom nav + Navigation
│       ├── data/
│       │   ├── api/                   ← ApiClient, AuthApi, ExamApi, AdminApi, AdminQuestionApi
│       │   ├── local/                 ← LocalExamDataSource, OfflineExamRepository (AES-128-GCM .vsa)
│       │   ├── model/                 ← Gson models (QuestionGroup, Matching, Admission…)
│       │   └── repository/            ← Auth, SessionContent, ExamHistory, Gamification, Flashcard
│       └── ui/
│           ├── auth/                  ← Splash, Login, Register
│           ├── home/                  ← HomeFragment (student dashboard)
│           ├── exam/                  ← ExamFragment, ExamSession (Kiosk LockTask), ExamReview, History
│           ├── practice/              ← PracticeFragment, Flashcards, Progress, AdmissionPredictor
│           └── admin/                 ← AdminActivity, Exam/Question/User management
│
├── web-admin/                         ← Web Admin & Student CBT Portal (v1.3.0)
│   ├── package.json
│   └── src/pages/
│       ├── Dashboard/                 ← KPI & system overview
│       ├── QuestionBank/              ← Question bank CRUD + audio
│       ├── Blueprints/                ← DB-backed 3D blueprint CRUD
│       ├── ExamWizard/                ← 4-step exam builder
│       ├── ImportQuestions/           ← Multi-format .xlsx/.json/.docx/.txt ingestion
│       ├── ReviewQueue/               ← Question review with KaTeX & Audio preview
│       ├── Schedules/                 ← Centralized exam windows (exam_windows)
│       ├── StudentCBT/                ← Lobby, StudentCBTWorkspace, StudentScorecard, AdmissionPredictor
│       └── Users/ & Tickets/          ← User management & issue tickets
│
├── VSAT/
│   ├── vsat-compass-api/              ← Backend Spring Boot 3.5.9 (v1.3.0)
│   │   ├── Dockerfile                 ← Multi-stage build
│   │   └── src/main/
│   │       ├── java/com/vsatcompass/api/
│   │       │   ├── config/            ← Security, Redis Cache, CORS, OpenAPI
│   │       │   ├── controller/        ← auth/, student/, admin/, collaborator/
│   │       │   ├── entity/            ← Entities + enums (QuestionGroup, ExamBlueprint, ExamWindow…)
│   │       │   ├── repository/        ← JPA repos + PESSIMISTIC_WRITE locks
│   │       │   ├── service/impl/      ← Session, AudioPlays, Blueprint, Multi-format Import, Admission
│   │       │   └── exception/         ← AppException, GlobalExceptionHandler (409 LockVersion)
│   │       └── resources/db/migration/ ← Flyway SQL migrations (V0..V18)
│   └── vsat_database_schema.sql       ← Base schema reference
│
├── acceptance-harness/                ← Clean-Room Acceptance Testing Harness (170 checks)
├── ops/                               ← Linux Home Server deployment & backup scripts
├── docs/                              ← Architecture docs, runbooks, error codes, media/
├── docker-compose.prod.yml            ← Production stack (Postgres 17 + Redis 7 + API + Web)
├── CHANGELOG.md
├── README.md
└── README.en.md
```

</details>

<details>
<summary><b>4. Production Endpoints &amp; Operations Runbooks</b></summary>

| Item | Value |
|------|-------|
| **Base URL** | `https://vsat-compass-api.onrender.com/api/v1/` |
| **Health Check** | `https://vsat-compass-api.onrender.com/api/v1/actuator/health` |
| **Region / Runtime** | Singapore (Render.com Free tier, Docker runtime) · Neon PostgreSQL (`ap-southeast-1`) |
| **Monitoring** | UptimeRobot keep-alive every 5 min *(Free tier spins down after 15m idle, ~60–90s cold start; new endpoints may take 3–5m JVM warm-up)* |

- **Implementation &amp; Acceptance Plan:** [`docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md`](docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md)
- **Deploy Runbook:** [`docs/DEPLOY_RUNBOOK.md`](docs/DEPLOY_RUNBOOK.md)
- **API Error Codes:** [`docs/API_ERROR_CODES.md`](docs/API_ERROR_CODES.md)
- **Android Release Runbook:** [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md)
- **Linux Home Server Roadmap:** [`docs/LINUX_HOME_SERVER_ROADMAP.md`](docs/LINUX_HOME_SERVER_ROADMAP.md)
- **Design Tokens &amp; UI Spec:** [`docs/DESIGN.md`](docs/DESIGN.md)
- **Pre-Linux Docker Stack:** `docker-compose.prod.yml`, `.env.prod.example`, `ops/scripts/`

</details>

---

## License &amp; Contact

Built for academic and research purposes · MIT License.
