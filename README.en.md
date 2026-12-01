<p align="right">
  <a href="README.md">Tiếng Việt</a> · <strong>English</strong>
</p>

<h1 align="center">
  <img src="docs/media/brand/banner.webp" alt="V-SAT Compass" width="100%">
</h1>

<p align="center">
  <strong>Build, deliver, and practice for V-SAT 2026 exams.</strong><br>
  Author exams from blueprints, manage test sessions, and let students practice in a browser or offline on Android.
</p>

<p align="center">
  <a href="https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml"><img src="https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status on main"></a>
  <a href="#android"><img src="https://img.shields.io/badge/Android-9%2B-4A3ABA?style=flat-square" alt="Requires Android 9 or later"></a>
</p>

<p align="center">
  <a href="#demo">Demo</a> ·
  <a href="#features">Features</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#testing">Testing</a>
</p>

## Demo

<p align="center">
  <img src="docs/media/gif/exam-wizard.gif" width="760" alt="Web Admin selects questions, previews the exam, and checks its structure in the four-step wizard">
</p>
<p align="center"><sub>Web Admin validates the exam structure before publishing.</sub></p>

## Features

### Web Admin

Administrators can build blueprints for eight V-SAT subjects, review questions, and manage test schedules in one portal.

- Import questions from Excel, JSON, Word, and TXT. Preview KaTeX formulas, reading passages, and audio.
- Assemble an exam in four steps, validate its structure, generate shuffled variants, and publish it for students.

### Student CBT

Students take exams in a browser with four V-SAT question formats. These cover true/false, four-option multiple choice, matching, and short answer.

- A Web Worker runs the timer. The current answer autosaves every 15 seconds if it has changed. Proctored sessions support fullscreen monitoring and audio playback limits.
- The server grades submissions using the exam's `ScoringProfile`, with a 150-point scale for standard V-SAT exams. Students can review solutions once released and explore admission estimates marked Safe, Fit, or Risk.

<p align="center">
  <img src="docs/media/gif/cbt-exam.gif" width="760" alt="A student completes an exam, submits it, and checks admission estimates in Student CBT">
</p>

### Android

Students can practice offline using included sample exams or downloaded `.vsa` packages. Offline packages use AES-GCM encryption.

- The app keeps answers on the device and uses WorkManager to sync eligible results when a connection returns.
- Proctored sessions support Lock Task. After submitting, students can review solutions and see which topics need more practice.

<p align="center">
  <img src="docs/media/gif/android-exam.gif" width="175" alt="Selecting and taking an exam in the Android app">
  &nbsp;
  <img src="docs/media/android/04-question-grid.webp" width="175" alt="Android exam question grid and answer status">
</p>

<details>
<summary>Exam blueprint and admission estimate screenshots</summary>

| Exam blueprint | Admission estimates |
| --- | --- |
| ![Exam blueprint showing topics, difficulty levels, and question formats](docs/media/web/05-blueprints.webp) | ![University programs and admission estimates based on scores](docs/media/cbt/04-admission.webp) |

</details>

## Quick start

### Web and API

Use **JDK 17**, **Node.js 22.12 or later**, and **PostgreSQL 17**. Create an empty database for local development so Flyway can initialize the schema when the API first starts.

1. In `VSAT/vsat-compass-api/`, create `.env` from `.env.example` if it does not already exist. Set `DATABASE_URL` (for example, `jdbc:postgresql://localhost:5432/vsat_compass_dev`), `DATABASE_USERNAME`, `DATABASE_PASSWORD`, and `JWT_SECRET` (Base64, at least 32 bytes after decoding). Set `SERVER_PORT=18080` to match the web dev server and Android debug build. If `.env.local` exists, Gradle loads its values after `.env`. [API environment template](VSAT/vsat-compass-api/.env.example)
2. From the repository root, open a terminal for the API.

   ```bash
   cd VSAT/vsat-compass-api
   ./gradlew bootRun
   ```

   On PowerShell, use `.\gradlew.bat bootRun`. [Swagger UI](http://localhost:18080/api/v1/swagger-ui.html) · [Health check](http://localhost:18080/api/v1/actuator/health)
3. Open a second terminal at the repository root for Web Admin and Student CBT.

   ```bash
   cd web-admin
   npm ci
   npm run dev
   ```

   [Open the web app](http://localhost:5173)

Students can create an account using `POST /auth/register` in Swagger. The acceptance harness seeds accounts and exams in a dedicated test database. [Clean-room acceptance](.github/workflows/auto-acceptance.yml)

### Android Emulator

Open the repository root in Android Studio, install Android SDK 36, and run module `:app` on an emulator with Android 9 or later. The debug build calls the development machine at `http://10.0.2.2:18080/api/v1/`. The release build uses the production API. [Android configuration](app/build.gradle.kts) · [APK releases](https://github.com/haizzdungnay/VSAT_COMPASS/releases)

## Architecture

Web Admin, Student CBT, and Android share a Spring Boot API. The API manages exam sessions and grades submissions against each exam's scoring profile. PostgreSQL stores application data, with Flyway managing migrations.

```mermaid
flowchart TD
  WEB["Web Admin · Student CBT<br/>React 19 · Vite 8"]
  APP["Android<br/>Java · Offline exams"]
  API["REST API<br/>Spring Boot 3.5.9"]
  DB[("PostgreSQL 17<br/>Flyway")]
  REDIS[("Redis 7")]

  WEB -->|REST / JWT| API
  APP -->|REST / JWT| API
  API --> DB
  API -.->|Cache when enabled| REDIS
```

| Directory | Contents |
| --- | --- |
| [`VSAT/vsat-compass-api/`](VSAT/vsat-compass-api) | REST API, access control, exam sessions, scoring, and database migrations |
| [`web-admin/`](web-admin) | Web Admin and Student CBT |
| [`app/`](app) | Android app, offline exam packages, and background sync |
| [`acceptance-harness/`](acceptance-harness) | Backend, web, and Android acceptance checks |

## Testing

The saved report from **November 30, 2026** records **170 of 170 acceptance checks** passing. GitHub Actions publishes results for each run on `main`. [Acceptance report](acceptance-harness/results/machine-summary.txt) · [CI history](https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml)

| Check | Run from | Command |
| --- | --- | --- |
| Backend unit tests | `VSAT/vsat-compass-api/` | `./gradlew test` |
| Android unit tests | Repository root | `./gradlew testDebugUnitTest` |
| Web lint and build | `web-admin/` | `npm run lint`, `npm run build` |
| Clean-room acceptance | Repository root | `node acceptance-harness/run-all.mjs` |

On Windows, use `.\gradlew.bat` in place of `./gradlew`. See the workflow to prepare the environment before running the acceptance suite. [Clean-room configuration](.github/workflows/auto-acceptance.yml)

## Documentation

- **Development** · [Backend API](VSAT/vsat-compass-api/README.md) · [Web Admin and CBT](web-admin/README.md) · [API error codes](docs/API_ERROR_CODES.md)
- **Deployment** · [API on Render](docs/DEPLOY_RUNBOOK.md) · [Build and sign the APK](docs/ANDROID_RELEASE.md) · [Linux server deployment plan](docs/LINUX_HOME_SERVER_DEPLOY_PLAN.md)
- **Project** · [Design system](docs/DESIGN.md) · [Implementation plan](docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md) · [Changelog](CHANGELOG.md)

The default Docker Compose setup needs a reverse proxy to forward `/api/v1` requests from the web app to the API. [Docker Compose configuration](docker-compose.prod.yml)

## License

Built for learning and research. Released under the [MIT License](LICENSE).
