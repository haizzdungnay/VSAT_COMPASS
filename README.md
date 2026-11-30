<p align="right">
  <b>Tiếng Việt</b> · <a href="README.en.md">English</a>
</p>

<p align="center">
  <img src="docs/media/brand/banner.webp" alt="V-SAT Compass — Hệ sinh thái khảo thí, ôn luyện & dự đoán trúng tuyển chuẩn V-SAT 2026" width="100%">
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
  <b>Nền tảng mô phỏng thi, đánh giá năng lực và ôn luyện V-SAT 2026 đa nền tảng</b><br>
  Backend Spring Boot 3.5.9 · Web Admin &amp; Student CBT (React 19) · Android Native (Java, Offline <code>.vsa</code>, Kiosk Mode)
</p>

---

## Demo trực quan

<!-- TODO(user-attachments): Kéo thả file vsat-compass-demo.mp4 (64s, 1.3 MB) vào comment Issue/PR GitHub rồi dán URL https://github.com/user-attachments/assets/<uuid> vào dòng trống ngay dưới để GitHub tự render trình phát video -->

<table>
  <tr>
    <td align="center" width="38%"><b>Web Admin · Wizard soạn đề 4 bước</b></td>
    <td align="center" width="38%"><b>Student CBT · Làm bài &amp; Xét tuyển</b></td>
    <td align="center" width="24%"><b>Android · Thi &amp; Chấm điểm</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/media/gif/exam-wizard.gif" alt="Quy trình tạo đề thi 4 bước trên Web Admin" width="100%"></td>
    <td align="center"><img src="docs/media/gif/cbt-exam.gif" alt="Quy trình làm bài CBT, nộp bài và dự đoán trúng tuyển" width="100%"></td>
    <td align="center"><img src="docs/media/gif/android-exam.gif" alt="Quy trình làm bài thi trên Android Native" width="190"></td>
  </tr>
</table>

---

## 3 phân hệ đồng bộ

<table>
  <tr>
    <td valign="top" width="33%">
      <h3 align="center">Web Admin Portal</h3>
      <p align="center"><img src="docs/media/web/01-dashboard.webp" alt="Web Admin Dashboard KPI" width="100%"></p>
      <ul>
        <li>Ma trận đề 3 chiều CRUD (<code>Blueprints</code>) cho 8 môn V-SAT 2026</li>
        <li>Wizard soạn đề 4 bước: lọc ngân hàng, kiểm định toàn vẹn, sinh biến thể hoán vị</li>
        <li>Import đa định dạng <code>.xlsx/.json/.docx/.txt</code> kèm preview KaTeX &amp; Audio</li>
        <li>Quản lý ca thi tập trung, hàng đợi duyệt câu hỏi và Ticket báo lỗi</li>
      </ul>
    </td>
    <td valign="top" width="33%">
      <h3 align="center">Student CBT Portal</h3>
      <p align="center"><img src="docs/media/cbt/02-workspace.webp" alt="Phòng thi trực tuyến Student CBT" width="100%"></p>
      <ul>
        <li>Đủ 4 dạng thức V-SAT (Đúng/Sai, MCQ 4 lựa chọn, Ghép hợp A–B, Điền đáp án)</li>
        <li>Timer Web Worker độc lập, auto-save 15s, điều hướng phím tắt <code>← → 1..4 F</code></li>
        <li>Chế độ giám sát chống gian lận toàn màn hình (Proctoring) &amp; khóa audio</li>
        <li>Bảng điểm thang 150 + dự đoán trúng tuyển Đại học (Safe / Fit / Risk)</li>
      </ul>
    </td>
    <td valign="top" width="33%">
      <h3 align="center">Android Native (v0.5.0)</h3>
      <p align="center"><img src="docs/media/android/05-result.webp" alt="Kết quả thi và phân tích chủ đề yếu trên Android" width="180"></p>
      <ul>
        <li>Backend-first kèm fallback offline 5 gói đề cục bộ, mã hóa <code>.vsa</code> AES-128-GCM</li>
        <li>Media3 ExoPlayer phát file nghe offline, đồng bộ nền qua WorkManager + DLQ</li>
        <li>Kiosk Mode <code>startLockTask()</code> chống thoát app trong ca thi giám sát</li>
        <li>Chấm điểm lại hoàn toàn trên server theo <code>ScoringProfile</code> V-SAT 2026</li>
      </ul>
    </td>
  </tr>
</table>

---

## Gallery màn hình thực tế

### Web Admin (`web-admin/`)

<table>
  <tr>
    <td width="50%"><img src="docs/media/web/02-exams.webp" alt="Danh sách đề thi V-SAT 2026" width="100%"></td>
    <td width="50%"><img src="docs/media/web/03-wizard-step1.webp" alt="ExamWizard Bước 1 - Thông tin chung & Quy chuẩn" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Danh sách đề thi &amp; bộ lọc môn học</sub></td>
    <td align="center"><sub>ExamWizard Bước 1 — Cấu hình đề &amp; Scoring Profile</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/04-wizard-preview.webp" alt="ExamWizard Bước 3 - Xem trước WYSIWYG và Kiểm định" width="100%"></td>
    <td width="50%"><img src="docs/media/web/05-blueprints.webp" alt="Ma trận đề thi 3 chiều V-SAT" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>ExamWizard Bước 3 — Xem trước &amp; Kiểm định toàn vẹn</sub></td>
    <td align="center"><sub>Ma trận đề thi 3 chiều (25 câu · 150 điểm thô)</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/06-question-bank.webp" alt="Ngân hàng câu hỏi với công thức KaTeX" width="100%"></td>
    <td width="50%"><img src="docs/media/web/07-import.webp" alt="Import câu hỏi đa định dạng Excel JSON Word TXT" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Ngân hàng câu hỏi — Hiển thị KaTeX &amp; trạng thái duyệt</sub></td>
    <td align="center"><sub>Import câu hỏi <code>.xlsx / .json / .docx / .txt</code></sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/media/web/08-settings.webp" alt="Cấu hình quy chuẩn điểm số và tham số giám sát" width="100%"></td>
    <td width="50%"><img src="docs/media/cbt/01-lobby.webp" alt="Sảnh thi Student CBT và cấu trúc 4 phần V-SAT" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Cấu hình quy chuẩn điểm &amp; giới hạn Proctoring</sub></td>
    <td align="center"><sub>Sảnh thi CBT — Cấu trúc 4 phần &amp; Danh sách đề công khai</sub></td>
  </tr>
</table>

### Student CBT &amp; Tuyển sinh (`web-admin/`)

<table>
  <tr>
    <td width="50%"><img src="docs/media/cbt/03-submit-confirm.webp" alt="Hộp thoại xác nhận nộp bài thi CBT" width="100%"></td>
    <td width="50%"><img src="docs/media/cbt/04-admission.webp" alt="Admission Matching Engine - Dự đoán trúng tuyển Đại học" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><sub>Xác nhận nộp bài với thống kê câu đã trả lời</sub></td>
    <td align="center"><sub>Dự đoán trúng tuyển Đại học (Safe / Fit / Risk)</sub></td>
  </tr>
</table>

### Android Native (`app/` — `v0.5.0`)

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/media/android/01-exam-list.webp" alt="Android - Kho đề thi V-SAT" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/02-exam-detail.webp" alt="Android - Chi tiết đề thi" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/03-exam-session.webp" alt="Android - Màn hình làm bài" width="210"></td>
  </tr>
  <tr>
    <td align="center"><sub>Kho đề thi &amp; tải gói offline</sub></td>
    <td align="center"><sub>Chi tiết đề &amp; nút vào thi</sub></td>
    <td align="center"><sub>Phòng thi, timer &amp; đồng bộ</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/media/android/04-question-grid.webp" alt="Android - Bảng câu hỏi và cờ đánh dấu" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/05-result.webp" alt="Android - Điểm số và chủ đề cần cải thiện" width="210"></td>
    <td align="center" width="33%"><img src="docs/media/android/06-review.webp" alt="Android - Xem lời giải chi tiết từng câu" width="210"></td>
  </tr>
  <tr>
    <td align="center"><sub>Bảng lưới câu hỏi &amp; nộp bài</sub></td>
    <td align="center"><sub>Kết quả &amp; nhận diện chủ đề yếu</sub></td>
    <td align="center"><sub>Lời giải chi tiết &amp; đối chiếu đáp án</sub></td>
  </tr>
</table>

---

## Kiến trúc hệ thống

```mermaid
flowchart LR
  AND["Android App<br>(Java · Offline .vsa AES-128-GCM · Kiosk)"] -->|REST + JWT| API["Spring Boot 3.5.9 API<br>(v1.3.0)"]
  WEB["Web Admin & Student CBT<br>(React 19 · Vite 8 · KaTeX)"] -->|REST + JWT| API
  API --> PG[("PostgreSQL 17<br>Flyway V0..V18 · 32+ bảng")]
  API --> RD[("Redis 7<br>LRU Cache")]
  AND -.->|Fallback offline| PACKS["5 Local JSON Packs<br>+ WorkManager Sync DLQ"]
```

### Luồng xử lý phiên thi (Hybrid Exam Flow)

```mermaid
sequenceDiagram
  autonumber
  actor U as Thí sinh (Android / Web CBT)
  participant C as Client (Timer & Local Map)
  participant API as Spring Boot API
  participant DB as PostgreSQL 17

  U->>API: POST /auth/login (JWT)
  U->>API: GET /exams (PUBLISHED + FREE)
  U->>API: POST /sessions/start
  API->>DB: Khởi tạo phiên + orderedQuestionIds
  API-->>C: sessionId + orderedQuestionIds
  loop Từng câu hỏi (không lộ đáp án)
    C->>API: GET /sessions/{id}/questions/{qId}
    API-->>C: Nội dung câu hỏi + Audio URL
  end
  Note over C: CountDownTimer & lưu đáp án tạm trên máy<br/>(Web auto-save 15s / Android offline queue)
  U->>C: Bấm Nộp bài
  C->>API: POST /sessions/{id}/client-submit
  API->>DB: Chấm lại hoàn toàn theo ScoringProfile V-SAT 2026
  API-->>U: Điểm chính thức + Answer Keys + Giải thích
```

---

## Hướng dẫn chạy nhanh (Quick Start)

### 1. Chạy toàn bộ stack bằng Docker (Khuyên dùng)

```bash
cp .env.prod.example .env.prod
# Điền POSTGRES_PASSWORD, JWT_SECRET, REDIS_PASSWORD...
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

### 2. Chạy từng thành phần (Local Dev)

<details open>
<summary><b>Backend API (Spring Boot 3.5.9 · Java 17)</b></summary>

```bash
cd VSAT/vsat-compass-api
cp .env.example .env
# Cấu hình DATABASE_URL (PostgreSQL 17 / Neon), DATABASE_USERNAME, DATABASE_PASSWORD, JWT_SECRET
./gradlew bootRun          # Windows: gradlew.bat bootRun
```

- API mặc định: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/api/v1/swagger-ui.html`
- Khởi tạo schema thủ công lần đầu (nếu chưa dùng Flyway): chạy `VSAT/vsat_database_schema.sql` trên Neon SQL Editor hoặc PostgreSQL 17.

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

1. Mở thư mục `VSAT_COMPASS/` bằng **Android Studio Hedgehog+**.
2. Sync Gradle và chạy module `:app` trên Emulator hoặc thiết bị thật (Android 9+).
3. Mặc định cả `debug` và `release` trỏ về backend production (`USE_LOCAL_BACKEND = false`); đổi sang local trong `app/build.gradle.kts` khi phát triển offline/LAN.

</details>

---

## Tài khoản kiểm thử (Seed Dev)

> **Lưu ý bảo mật:** Các tài khoản dưới đây chỉ dùng cho môi trường dev/staging khi seed tự động; môi trường production bắt buộc đổi mật khẩu.

| Email | Mật khẩu | Vai trò | Quyền hạn chính |
|-------|----------|---------|-----------------|
| `student@vsat.com` | `Student@123` | `STUDENT` | Làm bài thi CBT/Android, xem bảng điểm, dự đoán xét tuyển, gửi ticket |
| `collab@vsat.com` | `Admin@123` | `COLLABORATOR` | Soạn câu hỏi, chỉnh sửa nháp, nộp duyệt nội bộ |
| `content@vsat.com` | `Admin@123` | `CONTENT_ADMIN` | Quản lý đề thi, ma trận, ca thi, phê duyệt câu hỏi |
| `admin@vsat.com` | `Admin@123` | `SUPER_ADMIN` | Toàn quyền hệ thống, quản lý người dùng &amp; cấu hình |

---

## Tech Stack

| Thành phần | Công nghệ &amp; Phiên bản |
|------------|--------------------------|
| **Backend API (`VSAT/vsat-compass-api/`)** | Java 17 · Spring Boot 3.5.9 · Spring Security + JWT (`jjwt 0.12.5`) · PostgreSQL 17 · Flyway (`V0..V18`) · Redis 7 (LRU) · Apache POI 5.3.0 · Lombok + MapStruct · springdoc OpenAPI 2.5.0 · Gradle 8.7 |
| **Web Admin &amp; CBT (`web-admin/`)** | React 19.2.8 · TypeScript ~6.0.2 · Vite 8.3.0 · Tailwind CSS 3.4.19 · KaTeX 0.19.0 · Oxlint 1.81.0 |
| **Android Native (`app/`)** | Java 11 · Android SDK 36 (minSdk 28) · Retrofit 2.11.0 · OkHttp 4.12.0 · Gson 2.11.0 · Glide 4.16.0 · Media3 ExoPlayer · WorkManager · Jetpack Navigation 2.8.5 / Lifecycle 2.8.7 · Material Components 1.13.0 |
| **Hạ tầng &amp; QA** | Docker Multi-stage · Render.com (Singapore) · Neon Serverless PostgreSQL (`ap-southeast-1`) · Clean-Room Acceptance Harness (`acceptance-harness/`) · Automated CDP UI Verification |

---

## Chất lượng &amp; Kiểm chuẩn Thực tế

| Hạng mục | Kết quả (`v1.3.0` / `android/v0.5.0`) | Chi tiết |
|----------|---------------------------------------|----------|
| Backend Unit Tests | **402 / 402 passed** (100%) | 35 suites (JUnit 5 + Mockito + Spring Security Test) |
| Android Unit Tests | **280 / 280 passed** (100%) | 48 suites (Robolectric + JVM unit tests) |
| Clean-Room Acceptance Checks | **170 / 170 passed** (100%) | `acceptance-harness/` (gồm 44 ca `vsat-format`) |
| Manual UI Cases (Automated CDP) | **5 / 5 passed** (100%) | `scripts/verify-vsat-manual-ui.mjs` (`VF-D07`, `VF-E05`, `VF-G01..G03`) |
| Web Admin / CBT Build &amp; Lint | **PASS · 0 errors / 0 warnings** | `tsc -b && vite build` + Oxlint |
| Database &amp; Migrations | **V0 → V18** (19 migrations) | 32+ bảng, 20 custom ENUM types, 8 môn V-SAT, `exam_sections`, `scoring_profiles` |
| Local Offline Exam Packs | **5 bộ đề chuẩn hóa** | Toán cơ bản/nâng cao, Tiếng Anh cơ bản/nâng cao, Vật lí |

<details>
<summary><b>Lệnh chạy bộ kiểm thử (Backend, Android, Web, Acceptance Harness)</b></summary>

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

## Chi tiết kỹ thuật (Mở rộng)

<details>
<summary><b>1. API Modules (v1.3.0 — 19 modules hoàn thiện)</b></summary>

| Module | Base Path | Endpoints Chính | Trạng thái |
|--------|-----------|-----------------|------------|
| Auth | `/auth` | register, login, refresh, logout, getMe, updateProfile, changePassword | ✅ Done |
| Session Engine | `/sessions` | start (`orderedQuestionIds`), client-submit, server-submit, get-question, answer-keys | ✅ Done |
| Session Answers | `/sessions/{id}/answers` | lưu từng câu, khôi phục trạng thái làm bài, xóa đáp án đã lưu | ✅ Done |
| Audio Plays | `/sessions/{id}/audio-plays` | đếm lượt nghe, khóa bi quan `PESSIMISTIC_WRITE`, chặn quá `maxPlays` (409) | ✅ Done |
| Subjects (Public) | `/subjects` | danh mục 8 môn thi (`MATH`, `ENG`, `PHY`, `CHEM`, `BIO`, `HIS`, `GEO`, `LIT`), chủ đề | ✅ Done |
| Questions (Collaborator) | `/collaborator/questions` | soạn câu hỏi, danh sách, chi tiết, cập nhật, nộp duyệt | ✅ Done |
| Questions (Admin) | `/admin/questions` | hàng đợi duyệt, picker lọc ma trận, approve, request revision, reject | ✅ Done |
| Blueprints (Admin) | `/admin/blueprints` | DB-backed ma trận đề 3 chiều CRUD, khóa xóa khi đang dùng (409), cache evict | ✅ Done |
| Scoring Profiles (Admin) | `/admin/scoring-profiles` | liệt kê quy chuẩn chấm điểm (`ScoringProfile`) cho ExamWizard &amp; chấm động | ✅ Done |
| Schedules / Windows | `/admin/exam-windows` | quản lý ca thi, phòng thi tập trung, đếm thí sinh, mở/đóng ca | ✅ Done |
| Exams (Admin) | `/admin/exams` | metadata CRUD, composition add/remove/reorder, publish + `exam_sections`, lockVersion 409 | ✅ Done |
| Exams (Public) | `/exams` | danh sách đề `PUBLISHED` + `FREE`, chi tiết đề chống leak 404 | ✅ Done |
| Student Stats | `/my-stats` | thống kê môn học (`/topics`), nhận diện chủ đề yếu (`/weak-topics`) | ✅ Done |
| Admissions | `/admissions` | tra cứu điểm chuẩn đại học, dự đoán trúng tuyển (Safe/Fit/Risk) | ✅ Done |
| Tickets | `/tickets` &amp; `/admin/tickets` | báo lỗi câu hỏi từ thí sinh, admin phân loại, xử lý, cập nhật trạng thái | ✅ Done |
| Dashboard | `/admin/stats` | tổng quan KPI số liệu thời gian thực | ✅ Done |
| User Management | `/admin/users` | danh sách người dùng, đổi vai trò, khóa/mở khóa tài khoản | ✅ Done |
| Multi-format Import | `/admin/questions/import` | nạp `.xlsx`, `.json`, `.docx`, `.txt` có xem trước KaTeX &amp; audio | ✅ Done |
| Question Groups | `/admin/questions` | quản lý chùm câu hỏi đọc hiểu / ngữ liệu chung kèm audio | ✅ Done |

</details>

<details>
<summary><b>2. Android — Backend Dependency Map, Local Packs, Sync Labels &amp; Release v0.5.0</b></summary>

### Chế độ vận hành (`CLIENT_SIDE_EXAM_PROCESSING = true`, `USE_BACKEND_EXAM_CONTENT = true`)
- Đăng nhập, hồ sơ, danh sách/chi tiết đề và nội dung câu hỏi ưu tiên backend (`orderedQuestionIds` từ `POST /sessions/start`).
- Timer và chọn/lưu tạm đáp án chạy trên thiết bị; gói `.vsa` offline (AES-128-GCM) xếp hàng đồng bộ qua `WorkManager` (lỗi `4xx` chuyển DLQ).
- Khi nộp bài (`POST /sessions/{sessionId}/client-submit`), **server chấm điểm lại hoàn toàn** theo quy chuẩn V-SAT 2026 (`ScoringProfile`).

### API Dependency Map
- **Bắt buộc backend:** `POST /auth/login`, `POST /auth/register`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me`
- **Tùy chọn backend (không chặn làm bài):** `POST /sessions/start`, `POST /sessions/{id}/client-submit`, `GET /sessions/{id}/questions/{qId}`, `GET /sessions/{id}/answer-keys`, `GET /exams`, `GET /exams/{id}`
- **Không bắt buộc để giữ nhịp offline:** `POST /sessions/{id}/answers`, `POST /sessions/{id}/submit`

### Quy ước bộ đề local fallback (`app/src/main/assets/sample_*.json`)
App tự scan `sample_*.json` (mỗi câu cần field `explanation` cho màn Review):
- `sample_math_exam.json` — Toán cơ bản (50 câu, 90 phút)
- `sample_math_exam_2.json` — Toán nâng cao (30 câu, 60 phút)
- `sample_english_exam.json` — Tiếng Anh cơ bản (8 câu, 20 phút)
- `sample_english_exam_2.json` — Tiếng Anh nâng cao (30 câu, 45 phút)
- `sample_physics_exam.json` — Vật lí cơ bản (8 câu, 20 phút)

### Nhãn trạng thái sync &amp; Dev Tools
- `Sync: local-only`: làm bài hoàn toàn local, chưa có session online.
- `Sync: online enabled`: đã bootstrap session online, sẵn sàng đồng bộ kết quả cuối.
- **Dev Tools (debug build only):** Vào `ProfileFragment` → **long-press tên hiển thị** để inject 50 mock history hoặc xóa lịch sử.

### Android Release (`android/v0.5.0`)
- Phiên bản: **`v0.5.0`** (`versionCode = 5`, `versionName = "0.5.0"`), R8 full shrinking + ProGuard, APK Signature Scheme v2.
- Artifact release: `app/build/outputs/apk/release/app-release.apk` (`4,375,533` bytes, ~4.17 MiB). Xem quy trình ký số tại [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md).

</details>

<details>
<summary><b>3. Cấu trúc thư mục dự án</b></summary>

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
│           ├── home/                  ← HomeFragment (dashboard student)
│           ├── exam/                  ← ExamFragment, ExamSession (Kiosk LockTask), ExamReview, History
│           ├── practice/              ← PracticeFragment, Flashcards, Progress, AdmissionPredictor
│           └── admin/                 ← AdminActivity, Exam/Question/User management
│
├── web-admin/                         ← Web Admin & Student CBT Portal (v1.3.0)
│   ├── package.json
│   └── src/pages/
│       ├── Dashboard/                 ← KPI & tổng quan hệ thống
│       ├── QuestionBank/              ← Quản lý ngân hàng câu hỏi + audio
│       ├── Blueprints/                ← DB-backed ma trận đề 3 chiều CRUD
│       ├── ExamWizard/                ← Trình soạn đề 4 bước
│       ├── ImportQuestions/           ← Nạp đa định dạng .xlsx/.json/.docx/.txt
│       ├── ReviewQueue/               ← Duyệt câu hỏi KaTeX & Audio preview
│       ├── Schedules/                 ← Quản lý ca thi tập trung (exam_windows)
│       ├── StudentCBT/                ← Sảnh thi, StudentCBTWorkspace, StudentScorecard, AdmissionPredictor
│       └── Users/ & Tickets/          ← Quản lý người dùng & xử lý báo lỗi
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
├── docs/                              ← Tài liệu kiến trúc, runbooks, API error codes, media/
├── docker-compose.prod.yml            ← Production stack (Postgres 17 + Redis 7 + API + Web)
├── CHANGELOG.md
├── README.md
└── README.en.md
```

</details>

<details>
<summary><b>4. Production Endpoints &amp; Tài liệu vận hành</b></summary>

| Mục | Giá trị |
|-----|---------|
| **Base URL** | `https://vsat-compass-api.onrender.com/api/v1/` |
| **Health Check** | `https://vsat-compass-api.onrender.com/api/v1/actuator/health` |
| **Region / Runtime** | Singapore (Render.com Free tier, Docker runtime) · Neon PostgreSQL (`ap-southeast-1`) |
| **Monitoring** | UptimeRobot keep-alive 5 phút/lần *(Free tier cold start ~60–90s khi idle 15 phút; endpoint mới có thể cần thêm 3–5 phút JVM warm-up)* |

- **Kế hoạch triển khai &amp; Nghiệm thu:** [`docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md`](docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md)
- **Deploy Runbook:** [`docs/DEPLOY_RUNBOOK.md`](docs/DEPLOY_RUNBOOK.md)
- **API Error Codes:** [`docs/API_ERROR_CODES.md`](docs/API_ERROR_CODES.md)
- **Android Release Runbook:** [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md)
- **Linux Home Server Roadmap:** [`docs/LINUX_HOME_SERVER_ROADMAP.md`](docs/LINUX_HOME_SERVER_ROADMAP.md)
- **Design Tokens &amp; UI Spec:** [`docs/DESIGN.md`](docs/DESIGN.md)
- **Pre-Linux Docker Stack:** `docker-compose.prod.yml`, `.env.prod.example`, `ops/scripts/`

</details>

---

## License &amp; Liên hệ

Dự án phát triển phục vụ mục đích học thuật và nghiên cứu · Giấy phép MIT.
