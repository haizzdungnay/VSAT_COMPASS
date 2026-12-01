<p align="right">
  <strong>Tiếng Việt</strong> · <a href="README.en.md">English</a>
</p>

<h1 align="center">
  <img src="docs/media/brand/banner.webp" alt="V-SAT Compass" width="100%">
</h1>

<p align="center">
  <strong>Soạn đề theo ma trận, tổ chức thi thử và ôn luyện V-SAT 2026.</strong><br>
  Quản lý đề và ca thi trên web. Làm bài trên trình duyệt hoặc ôn luyện offline trên Android.
</p>

<p align="center">
  <a href="https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml"><img src="https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml/badge.svg?branch=main" alt="Trạng thái CI nhánh main"></a>
  <a href="#android"><img src="https://img.shields.io/badge/Android-9%2B-4A3ABA?style=flat-square" alt="Yêu cầu Android 9 trở lên"></a>
</p>

<p align="center">
  <a href="#demo">Demo</a> ·
  <a href="#tính-năng">Tính năng</a> ·
  <a href="#chạy-thử">Chạy thử</a> ·
  <a href="#kiến-trúc">Kiến trúc</a> ·
  <a href="#kiểm-thử">Kiểm thử</a>
</p>

## Demo

<p align="center">
  <img src="docs/media/gif/exam-wizard.gif" width="760" alt="Web Admin chọn câu hỏi, xem trước và kiểm định nội dung trong trình soạn đề bốn bước">
</p>
<p align="center"><sub>Web Admin kiểm tra cấu trúc đề trước khi công bố.</sub></p>

## Tính năng

### Web Admin

Quản trị viên có thể xây dựng ma trận cho 8 môn V-SAT, duyệt câu hỏi và quản lý ca thi trong cùng cổng quản trị.

- Nhập câu hỏi từ Excel, JSON, Word và TXT. Xem trước công thức KaTeX, ngữ liệu đọc hiểu và audio.
- Soạn đề qua bốn bước, kiểm định cấu trúc, tạo biến thể hoán vị và công bố đề cho thí sinh.

### Student CBT

Thí sinh làm bài trên trình duyệt với bốn dạng câu hỏi V-SAT gồm Đúng/Sai, trắc nghiệm 4 lựa chọn, ghép hợp và điền đáp án.

- Đồng hồ đếm ngược chạy trong Web Worker. Câu đang làm được tự lưu mỗi 15 giây nếu có thay đổi. Ca có giám sát hỗ trợ toàn màn hình và giới hạn số lượt nghe.
- Máy chủ chấm bài theo cấu hình `ScoringProfile`, với thang 150 cho đề chuẩn V-SAT. Thí sinh xem lời giải khi được công bố và tham khảo mức An toàn, Phù hợp hoặc Rủi ro khi xét tuyển.

<p align="center">
  <img src="docs/media/gif/cbt-exam.gif" width="760" alt="Thí sinh làm bài, nộp bài và xem dự đoán xét tuyển trên Student CBT">
</p>

### Android

Thí sinh có thể ôn luyện khi mất mạng bằng đề mẫu có sẵn hoặc gói `.vsa` đã tải. Gói offline được mã hóa bằng AES-GCM.

- Ứng dụng giữ bài làm trên thiết bị và dùng WorkManager để đồng bộ kết quả đủ điều kiện khi có mạng.
- Ca thi có giám sát hỗ trợ Lock Task. Sau khi nộp bài, thí sinh có thể xem lời giải và các chủ đề cần cải thiện.

<p align="center">
  <img src="docs/media/gif/android-exam.gif" width="175" alt="Các bước chọn đề và làm bài trên ứng dụng Android">
  &nbsp;
  <img src="docs/media/android/04-question-grid.webp" width="175" alt="Bảng câu hỏi và trạng thái trả lời trên Android">
</p>

<details>
<summary>Ảnh ma trận đề và dự đoán xét tuyển</summary>

| Ma trận đề | Dự đoán xét tuyển |
| --- | --- |
| ![Ma trận đề theo chủ đề, mức độ và dạng câu hỏi](docs/media/web/05-blueprints.webp) | ![Danh sách ngành và mức dự đoán trúng tuyển theo điểm](docs/media/cbt/04-admission.webp) |

</details>

## Chạy thử

### Web và API

Cần **JDK 17**, **Node.js 22.12 trở lên** và **PostgreSQL 17**. Tạo một cơ sở dữ liệu rỗng dành riêng cho local dev để Flyway khởi tạo schema khi API chạy lần đầu.

1. Trong `VSAT/vsat-compass-api/`, tạo `.env` từ `.env.example` nếu chưa có. Điền `DATABASE_URL` (dạng `jdbc:postgresql://localhost:5432/vsat_compass_dev`), `DATABASE_USERNAME`, `DATABASE_PASSWORD` và `JWT_SECRET` (Base64, ít nhất 32 byte sau giải mã). Đặt `SERVER_PORT=18080` để khớp với Web dev và Android debug. Nếu có `.env.local`, giá trị trong file đó được nạp sau `.env`. [Mẫu cấu hình API](VSAT/vsat-compass-api/.env.example)
2. Mở terminal ở thư mục gốc để chạy API.

   ```bash
   cd VSAT/vsat-compass-api
   ./gradlew bootRun
   ```

   Trên PowerShell, dùng `.\gradlew.bat bootRun`. [Swagger UI](http://localhost:18080/api/v1/swagger-ui.html) · [Health check](http://localhost:18080/api/v1/actuator/health)
3. Mở terminal thứ hai ở thư mục gốc để chạy Web Admin và Student CBT.

   ```bash
   cd web-admin
   npm ci
   npm run dev
   ```

   [Mở ứng dụng web](http://localhost:5173)

Thí sinh có thể tạo tài khoản bằng `POST /auth/register` trong Swagger. Bộ nghiệm thu tạo tài khoản và đề mẫu trong cơ sở dữ liệu kiểm thử riêng. [Clean-room acceptance](.github/workflows/auto-acceptance.yml)

### Android Emulator

Mở thư mục gốc bằng Android Studio, cài Android SDK 36 và chạy module `:app` trên emulator Android 9 trở lên. Bản debug dùng `http://10.0.2.2:18080/api/v1/` để gọi API trên máy phát triển. Bản release dùng API production. [Cấu hình Android](app/build.gradle.kts) · [Bản phát hành APK](https://github.com/haizzdungnay/VSAT_COMPASS/releases)

## Kiến trúc

Web Admin, Student CBT và Android dùng chung API Spring Boot. API quản lý phiên thi và chấm lại bài nộp theo cấu hình của đề. PostgreSQL lưu dữ liệu nghiệp vụ và Flyway quản lý migration.

```mermaid
flowchart TD
  WEB["Web Admin · Student CBT<br/>React 19 · Vite 8"]
  APP["Android<br/>Java · Gói đề offline"]
  API["REST API<br/>Spring Boot 3.5.9"]
  DB[("PostgreSQL 17<br/>Flyway")]
  REDIS[("Redis 7")]

  WEB -->|REST / JWT| API
  APP -->|REST / JWT| API
  API --> DB
  API -.->|Cache khi bật Redis| REDIS
```

| Thư mục | Nội dung |
| --- | --- |
| [`VSAT/vsat-compass-api/`](VSAT/vsat-compass-api) | REST API, phân quyền, phiên thi, chấm điểm và migration |
| [`web-admin/`](web-admin) | Web Admin và Student CBT |
| [`app/`](app) | Ứng dụng Android, gói đề offline và đồng bộ nền |
| [`acceptance-harness/`](acceptance-harness) | Kịch bản nghiệm thu backend, web và Android |

## Kiểm thử

Báo cáo lưu ngày **30/11/2026** ghi nhận **170/170 tiêu chí** nghiệm thu đạt. Kết quả từng lần chạy trên nhánh `main` có trong GitHub Actions. [Báo cáo nghiệm thu](acceptance-harness/results/machine-summary.txt) · [Lịch sử CI](https://github.com/haizzdungnay/VSAT_COMPASS/actions/workflows/ci.yml)

| Kiểm tra | Thư mục chạy | Lệnh |
| --- | --- | --- |
| Backend unit test | `VSAT/vsat-compass-api/` | `./gradlew test` |
| Android unit test | Gốc repo | `./gradlew testDebugUnitTest` |
| Web lint và build | `web-admin/` | `npm run lint`, `npm run build` |
| Nghiệm thu clean-room | Gốc repo | `node acceptance-harness/run-all.mjs` |

Trên Windows, dùng `.\gradlew.bat` thay cho `./gradlew`. Xem workflow để thiết lập môi trường trước khi chạy nghiệm thu. [Cấu hình clean-room](.github/workflows/auto-acceptance.yml)

## Tài liệu

- **Phát triển** · [Backend API](VSAT/vsat-compass-api/README.md) · [Web Admin và CBT](web-admin/README.md) · [Mã lỗi API](docs/API_ERROR_CODES.md)
- **Triển khai** · [API trên Render](docs/DEPLOY_RUNBOOK.md) · [Ký và build APK](docs/ANDROID_RELEASE.md) · [Kế hoạch máy chủ Linux](docs/LINUX_HOME_SERVER_DEPLOY_PLAN.md)
- **Dự án** · [Hệ thống thiết kế](docs/DESIGN.md) · [Kế hoạch triển khai](docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md) · [Nhật ký thay đổi](CHANGELOG.md)

Cấu hình Docker Compose mặc định cần reverse proxy chuyển yêu cầu `/api/v1` từ web tới API. [Cấu hình Docker Compose](docker-compose.prod.yml)

## Giấy phép

Dự án phục vụ học tập và nghiên cứu theo [giấy phép MIT](LICENSE).
