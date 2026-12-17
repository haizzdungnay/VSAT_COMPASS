# KẾ HOẠCH TRIỂN KHAI THƯƠNG MẠI HÓA THỰC TẾ (COMMERCIALIZATION IMPLEMENTATION PLAN)
## V-SAT COMPASS: TỪ MVP KỸ THUẬT ĐẾN SẢN PHẨM THƯƠNG MẠI HOÀN CHỈNH

> **Trạng thái:** `ĐÃ HOÀN THÀNH GATE 1 (SEC-1..SEC-6) + GATE 2 (MON-1, MON-2, AUTH-1, MEDIA-1, WEB-1) + OPS-2 Hardening + Audit Logs + Leaderboard Anti-Farm + Android MOB-1 Core`  
> **Baseline hiện tại:** Backend & Web (git tag `v1.4.0`, manifest `1.3.0`, Flyway `V0..V25`, 585 Backend unit tests + 8 CI PG/Redis integration tests, 52 Web Vitest/RTL tests) | Android `v1.0.0` (`versionCode = 6`, `applicationId = vn.vsatcompass.app`, 320 unit tests)  
> **Mục tiêu đích:** Đưa V-SAT Compass từ MVP/Prototype kỹ thuật lên sản phẩm thương mại an toàn, thu phí được, tuân thủ chính sách Google Play & pháp lý Việt Nam, vận hành ổn định ở quy mô 200–500 người dùng đồng thời (CCU).

---

## MỤC LỤC

1. [Section 0: Chiến lược Ra mắt Thực tế & Nguyên tắc Thực thi](#section-0-chiến-lược-ra-mắt-thực-tế--nguyên-tắc-thực-thi)
2. [Section 1: Phase 1 — Vá Lỗ hổng Bảo mật & Chống Gian lận P0 (Tuần 1–2)](#section-1-phase-1--vá-lỗ-hổng-bảo-mật--chống-gian-lận-p0-tuần-12--gono-go-cho-closed-beta)
3. [Section 2: Phase 2 — Tính năng Thương mại, Tài khoản, Media & Hoàn thiện UX (Tuần 3–6)](#section-2-phase-2--tính-năng-thương-mại-tài-khoản-media--hoàn-thiện-ux-tuần-36)
4. [Section 3: Phase 3 — Hạ tầng Production, Khả năng chịu tải & Giám sát (Tuần 7–8)](#section-3-phase-3--hạ-tầng-production-khả-năng-chịu-tải--giám-sát-tuần-78)
5. [Section 4: Phase 4 — Nội dung, Pháp lý & Quy trình Go-Live (Tuần 8–10)](#section-4-phase-4--nội-dung-pháp-lý--quy-trình-go-live-tuần-810)
6. [Section 5: Dự toán Chi phí Vận hành & Release Gates (Checklist Go/No-Go)](#section-5-dự-toán-chi-phí-vận-hành-tối-thiểu--release-gates-checklist-gono-go)

---

## SECTION 0: CHIẾN LƯỢC RA MẮT THỰC TẾ & NGUYÊN TẮC THỰC THI

### 0.1. Chiến lược Ra mắt 2 Chặng (Tối ưu dòng tiền & giảm rủi ro)

Do hiện tại dự án mới có **Android Native** (chưa có iOS — trong khi tỷ lệ học sinh THPT dùng iPhone tại Việt Nam rất lớn) và chưa có tích hợp Google Play Billing (chi phí hoa hồng 15–30%), chiến lược triển khai thực tế nên chia làm 2 chặng:

- **Chặng A — Soft Launch (Web-first + VietQR | Sau Phase 1 + Phase 2 lõi):**
  - Hoàn thiện **Web Student CBT responsive tốt trên cả Mobile/Tablet** để học sinh dùng iOS hay Android đều làm bài thi được ngay trên trình duyệt mà không phải chờ app iOS.
  - Tích hợp thanh toán **VietQR tự động (SePay / Casso hoặc VNPay / MoMo)** trên Web để bán **gói ôn thi B2C** hoặc bán **tài khoản B2B cho trung tâm luyện thi / giáo viên** (phí giao dịch thấp, dòng tiền về nhanh, không phụ thuộc duyệt Store).
- **Chặng B — Public Launch + Google Play Store (Sau Phase 3 & Phase 4):**
  - Đổi `applicationId` khỏi `com.example.*`, bổ sung xóa tài khoản trong app, tích hợp **Google Play Billing** (hoặc mô hình chỉ cấp quyền đọc/thi từ tài khoản đã đăng ký hợp lệ theo đúng chính sách Google Play), đóng gói `.aab` và phát hành theo tỷ lệ 10% → 50% → 100%.

### 0.2. Nguyên tắc Thực thi Bắt buộc (Guardrails)

1. **Không triển khai lên Production khi chưa qua kiểm chuẩn:** Mọi thay đổi ở Phase 1 phải có unit test / integration test và chạy lại `acceptance-harness/` trước khi merge.
2. **Bảo mật Secrets tuyệt đối:** Không commit `.env`, `keystore.properties`, `vsat-release.keystore`, `JWT_SECRET`, mật khẩu DB hay API key vào Git. Các file cấu hình mẫu chỉ chứa placeholder rỗng hoặc hướng dẫn sinh secret.
3. **Quy chuẩn Git Commit:** Commit rõ ràng theo từng task ID (`SEC-1`, `MON-1`, v.v.); tuyệt đối không thêm trailer AI (`Co-Authored-By`) vào commit message.
4. **Không chạy script test phá hoại lên DB Production:** Mọi bài test tải (k6) và acceptance harness chỉ chạy trên môi trường Staging / Docker local biệt lập.

### 0.3. Sơ đồ Lộ trình 4 Phase (Ước lượng 8–10 tuần)

```text
Phase 1: Bảo mật & Chống gian lận P0 (Tuần 1–2) ──▶ [GATE 1: Closed Beta Miễn phí]
   │
   ▼
Phase 2: Thanh toán, Tài khoản, Media & UX (Tuần 3–6) ──▶ [GATE 2: Soft Launch Web + VietQR]
   │
   ▼
Phase 3: Hạ tầng VPS/Cloud, Hardening & Load Test (Tuần 7–8) ──▶ [GATE 3: Sẵn sàng chịu tải 200–500 CCU]
   │
   ▼
Phase 4: Nội dung chuẩn, Pháp lý & Go-Live (Tuần 8–10) ──▶ [GATE 4: Public Launch & Google Play]
```

---

## SECTION 1: PHASE 1 — VÁ LỖ HỔNG BẢO MẬT & CHỐNG GIAN LẬN P0 (Tuần 1–2 | Go/No-Go cho Closed Beta)

> **Mục tiêu:** Đóng toàn bộ các lỗ hổng có thể bị khai thác để chiếm quyền Admin, vượt qua đăng nhập, gian lận thời gian/đáp án bài thi hoặc làm sập server. Chưa qua Phase 1 tuyệt đối không cho người dùng ngoài truy cập.

### `SEC-1`: Web Auth Hardening (Gỡ bỏ Hardcoded Credentials & Auth Bypass) [x]
- **Vấn đề thực tế:**
  - `web-admin/src/services/api.ts` (dòng 117–159) nhúng sẵn `admin@vsat.com` / `Admin@123` và `student.bao@gmail.com` / `Student@123` trong bundle JS, đồng thời tự động đăng nhập lại mỗi khi thiếu token hoặc nhận HTTP `401`.
  - `web-admin/src/App.tsx` (dòng 26–31, 43–51, 144–159) mặc định user chưa đăng nhập vào thẳng `'ADMIN'`; logout chỉ đổi trạng thái UI mà không xóa `localStorage` token hay gọi `/auth/logout`.
  - `web-admin/src/components/layout/Header.tsx` (dòng 52–74) có nút chuyển 1-click giữa `STUDENT` và `ADMIN`.
  - `web-admin/src/pages/Login/index.tsx` (dòng 14–46) không kiểm tra kết quả trả về từ API, vẫn gọi `onLoginSuccess` cả khi vào `catch` hoặc sai mật khẩu.
- **Công việc cần làm:**
  1. Xóa toàn bộ mật khẩu/email mẫu (`admin@vsat.com`, `Admin@123`, `student.bao@gmail.com`, `Student@123`) và hàm auto-login khỏi `web-admin/src/services/api.ts` và `web-admin/src/pages/Login/index.tsx`.
  2. Chỉnh `App.tsx` mặc định trạng thái chưa đăng nhập (`LOGGED_OUT` / `null`) khi chưa có token hợp lệ; lấy role từ payload của API `/auth/me` thay vì tin `vsat_web_role` trong `localStorage`.
  3. Gỡ bỏ hoàn toàn nút chuyển role nhanh trên `Header.tsx`.
  4. Sửa `Login/index.tsx`: chỉ gọi `onLoginSuccess` khi API trả về access token + profile hợp lệ; hiển thị thông báo lỗi rõ ràng khi sai tài khoản/mật khẩu hoặc lỗi mạng.
  5. Hoàn thiện luồng token trên Web: tích hợp `/auth/refresh` khi nhận `401` (có khóa tránh gọi trùng đồng thời); khi logout phải gọi `POST /auth/logout` và xóa sạch toàn bộ token keys (`vsat_admin_access_token`, `vsat_student_access_token`, refresh token) khỏi storage. Tách riêng token storage hoặc dùng cookie `HttpOnly` (khuyến nghị nâng cấp sang `HttpOnly` cookie ở cuối Phase 1/đầu Phase 2).
- **Tiêu chí nghiệm thu:** Build production (`npm run build`) và grep trong `dist/assets/*.js` không còn chuỗi `Admin@123`, `Student@123`, `admin@vsat.com`; nhập sai mật khẩu tại màn Login bị từ chối; mở tab ẩn danh vào thẳng trang chủ phải hiện màn Login; sau khi Logout gọi lại API trả về `401`.

### `SEC-2`: Backend JWT & Account Lock Enforcement [x]
- **Vấn đề thực tế:**
  - `JwtUtils.java` (dòng 30–49) ký Access Token và Refresh Token bằng cùng key và không có claim phân biệt loại token (`typ`). `JwtAuthenticationFilter.java` (dòng 34–43) chấp nhận cả Refresh Token (hạn 30 ngày, kể cả sau logout) làm Bearer token gọi API.
  - `JwtAuthenticationFilter.java` (dòng 36–42) và `AuthServiceImpl.java` (`refreshToken`, dòng 91–110) không kiểm tra `isEnabled()` / `isAccountNonLocked()` (`UserStatus.LOCKED` / `DEACTIVATED`). `AdminUserServiceImpl.java` (`lockUser`, dòng 77–84) khóa tài khoản nhưng không thu hồi refresh tokens.
  - `RefreshToken.java` (dòng 24–25) và `AuthServiceImpl.java` (dòng 190–197) lưu plaintext refresh token trong DB và không có phát hiện tái sử dụng (reuse detection).
  - `AuthServiceImpl.java` (dòng 40) gọi `existsByEmail` trước khi lowercase/trim (dòng 46), gây lỗi `400 DATA_INTEGRITY_VIOLATION` thay vì `AUTH_EMAIL_TAKEN` nếu trùng email khác hoa/thường.
- **Công việc cần làm:**
  1. Trong `JwtUtils.java`: thêm claim `typ` (`"access"` hoặc `"refresh"`), đồng thời thêm helper kiểm tra đúng loại token.
  2. Trong `JwtAuthenticationFilter.java`: từ chối mọi token không phải `typ = "access"`; kiểm tra `userDetails.isEnabled() && userDetails.isAccountNonLocked()` (trả `401`/`403` nếu tài khoản đã bị khóa/vô hiệu hóa).
  3. Trong `AuthServiceImpl.java`:
     - Băm SHA-256 refresh token trước khi lưu và tra cứu trong bảng `refresh_tokens`.
     - Trong `refreshToken()`: kiểm tra `user.getStatus() == ACTIVE`; nếu nhận thấy một refresh token **đã bị revoke trước đó** được gửi lại (dấu hiệu bị đánh cắp), thu hồi toàn bộ refresh tokens của user đó ngay lập tức.
     - Trong `register()`: chuẩn hóa `trim().toLowerCase()` trước khi gọi `existsByEmail`.
  4. Trong `AdminUserServiceImpl.java`: khi `lockUser()` hoặc hạ quyền/vô hiệu hóa user, gọi `refreshTokenRepository.revokeAllByUserId(userId)` (và evict cache user nếu có).
- **Tiêu chí nghiệm thu:** Unit/Integration tests xác minh: dùng refresh token gọi `/auth/me` bị `401`; admin khóa tài khoản thì access token hiện tại bị chặn ngay lập tức và `/auth/refresh` bị từ chối; đăng ký email trùng khác chữ hoa/thường trả đúng mã lỗi `AUTH_EMAIL_TAKEN`.

### `SEC-3`: Backend Exam Access Control & Server-Side Timer [x]
- **Vấn đề thực tế:**
  - `SessionServiceImpl.java` (`POST /sessions/start`, dòng 99–164) không truy vấn `examRepository`, không kiểm tra đề có tồn tại, ở trạng thái `PUBLISHED`, thuộc loại `FREE` hay user đã mua quyền (`user_exam_access`). Nếu client bỏ trống `examWindowId` sẽ bỏ qua kiểm tra khung giờ ca thi, `maxAttempts`, và làm `ResultReleasePolicy` mặc định mở điểm & đáp án (`dòng 1192`).
  - `SessionServiceImpl.java` (dòng 341–567) không kiểm tra thời gian làm bài thực tế (`durationMinutes` / `examWindow.endAt + gracePeriodMinutes`) khi lưu câu trả lời hoặc nộp bài; `clientSubmit` (dòng 543, 559) lưu thẳng `request.getTimeSpentSeconds()` từ client.
  - `ExamSession` chưa có `@Version`; `startSession`, `serverSubmit`, `clientSubmit`, `recordViolation` không khóa bi quan (`findByIdForUpdate()`), gây race condition vượt `maxAttempts` hoặc double submit; `recordViolation()` (dòng 318) tự gọi `serverSubmit()` nội bộ nên bỏ qua `@CacheEvict`.
- **Công việc cần làm:**
  1. Trong `SessionServiceImpl.startSession()`:
     - Truy vấn `examRepository.findById(examId)`: bắt buộc trạng thái `PUBLISHED`. Nếu đề là `PAID` / `PACKAGE`, kiểm tra bản ghi hợp lệ trong `user_exam_access` (chưa hết hạn).
     - Nếu đề gắn với ca thi tập trung (`SCHEDULED_MOCK` / có `examWindow`), bắt buộc kiểm tra thời gian mở/đóng ca thi và `maxAttempts` (sử dụng khóa `PESSIMISTIC_WRITE` trên user/window hoặc lock kiểm soát concurrency). Không cho phép bỏ trống `examWindowId` để lách ca thi.
  2. Trong `submitAnswer`, `serverSubmit`, `clientSubmit`:
     - Tính `elapsedSeconds = Duration.between(session.getStartedAt(), Instant.now()).getSeconds()` trên server.
     - Từ chối lưu đáp án mới nếu quá `deadline` (`startedAt + durationMinutes + graceSeconds` hoặc `examWindow.endAt + graceSeconds`); nếu nộp bài trễ quá ngưỡng grace period, ghi nhận điểm từ các đáp án đã lưu hợp lệ trước hạn hoặc từ chối tùy chế độ, không tin `timeSpentSeconds` từ client (trừ trường hợp luồng offline `.vsa` có chữ ký đồng bộ riêng).
  3. Thêm `@Version` (Flyway `V20`) cho `ExamSession` và dùng `findByIdForUpdate()` khi submit/recordViolation; tách logic evict cache hoặc gọi qua self-proxy/service riêng để `recordViolation` khi tự động nộp bài vẫn xóa cache `leaderboard`.
- **Tiêu chí nghiệm thu:** Test tự động chứng minh: gọi `/sessions/start` với đề `DRAFT` hoặc `PAID` chưa mua bị `403`/`404`; nộp bài sau khi hết giờ + grace bị chặn sửa đáp án; gửi `timeSpentSeconds = 1` từ client nhưng server vẫn ghi nhận đúng thời gian thực từ `startedAt`; 5 request `startSession` đồng thời không vượt quá `maxAttempts = 1`.

### `SEC-4`: Chặn Lỗ hổng Rò rỉ Đáp án qua AI/Practice & Nghẽn DB Pool [x]
- **Vấn đề thực tế:**
  - `AiExplanationServiceImpl.java` (dòng 46–75, 105–109) và `PracticeServiceImpl.java` (dòng 60–86) cho phép bất kỳ `STUDENT` nào gửi `questionId` của câu hỏi `APPROVED`/`PUBLISHED` để lấy đáp án đúng và lời giải ngay cả khi đang trong phiên thi trực tuyến hoặc khi `ResultReleasePolicy` chưa mở đáp án.
  - `AiExplanationServiceImpl.java` (dòng 45) đặt `@Transactional(readOnly = true)` bao quanh lời gọi HTTP tới LLM (`OpenAiCompatibleLlmClient.java`, timeout 35s). Với `hikari.maximum-pool-size: 5` (`application.yml:120`), chỉ 5 request AI đồng thời có thể làm treo toàn bộ kết nối DB.
  - Chưa có giới hạn `max_tokens`, quota ngày/tháng theo user, và `cache`/`requestTimesByUser` dùng `ConcurrentHashMap` không TTL.
- **Công việc cần làm:**
  1. Chặn Answer-Key Oracle:
     - Ở `/ai/explain` và `/practice/grade`: kiểm tra nếu user hiện có `ExamSession` trạng thái `IN_PROGRESS` chứa `questionId` đó → trả `403`.
     - Kiểm tra nếu `questionId` thuộc một đề thi/ca thi tập trung mà `ResultReleasePolicy` chưa cho phép xem đáp án (`answersReleased == false`) và user chưa có lịch sử hoàn thành hợp lệ → từ chối giải thích/chấm lẻ. Lý tưởng nhất là tách riêng ngân hàng câu hỏi ôn tập (`PRACTICE`) khỏi đề thi chính thức (`EXAM_ONLY`), hoặc chỉ cho `/ai/explain` hoạt động khi truyền `sessionId` đã nộp bài và được phép xem đáp án.
  2. Gỡ `@Transactional` khỏi method gọi mạng ở `AiExplanationServiceImpl.java`: tách phần đọc DB (`TransactionTemplate` hoặc service helper ngắn) xong xuôi rồi mới gọi `llmClient.chat(...)`.
  3. Thiết lập `max_tokens` (ví dụ `600–800`) trong `OpenAiCompatibleLlmClient.ChatRequest`, bổ sung quota ngày/user (lưu Redis theo `ai_quota:{userId}:{yyyyMMdd}`, ví dụ 5–10 lượt/ngày cho Free và cao hơn cho gói trả phí), chuyển cache lời giải AI sang Redis Cache có TTL (ví dụ 7 ngày) để không tốn tiền gọi lại cùng một câu hỏi.
- **Tiêu chí nghiệm thu:** Học sinh đang thi thử hoặc chưa mở đáp án gọi `/ai/explain` hoặc `/practice/grade` nhận `403`; khi mock LLM delay 10s với 20 request AI đồng thời, các API khác (`/exams`, `/auth/me`) vẫn phản hồi bình thường không timeout Hikari pool.

### `SEC-5`: Backend Rate Limiting, CORS & Production Exposure [x]
- **Vấn đề thực tế:**
  - `RateLimitFilter.java` (dòng 36–104) chỉ chặn 3 endpoint `/auth/*`, tin header `X-Forwarded-For` đầu tiên (dễ bị spoof bằng header giả), và dùng `ConcurrentHashMap` không TTL (dễ gây OOM).
  - `SecurityConfig.java` (dòng 96) và `application.yml` (dòng 56–62, 109–133) mở công khai `/swagger-ui/**` và `/api-docs/**` ở môi trường `prod`.
  - `application.yml` (dòng 53) và `render.yaml` (dòng 26) cho phép `http://localhost:3000,http://localhost:5173` trong CORS mặc định.
- **Công việc cần làm:**
  1. Tắt Swagger/OpenAPI ở profile `prod`: đặt `springdoc.api-docs.enabled: false` và `springdoc.swagger-ui.enabled: false` trong block `prod` của `application.yml`; trong `SecurityConfig.java`, chỉ `permitAll` Swagger khi profile không phải `prod` (hoặc yêu cầu quyền `SUPER_ADMIN`).
  2. Nâng cấp `RateLimitFilter.java`:
     - Lấy IP chuẩn qua cấu hình `server.forward-headers-strategy: native` / `framework` (chỉ tin proxy đáng tin cậy như Cloudflare/Nginx nội bộ thay vì lấy phần tử đầu của `X-Forwarded-For`).
     - Chuyển bộ đếm rate limit sang **Redis** (hoặc Caffeine cache có `expireAfterAccess` + `maximumSize` nếu chạy 1 node) để không rò rỉ bộ nhớ.
     - Bổ sung rate limit cho `/exams/**`, `/sessions/**`, `/admissions/**`, `/tickets/**` và `/ai/**`.
  3. Làm sạch `CORS_ALLOWED_ORIGINS` trong cấu hình production (`render.yaml`, `.env.prod.example`), bỏ `localhost`, trim khoảng trắng trong `SecurityConfig.java:139`, và giới hạn `allowedHeaders` rõ ràng thay vì `"*"`.
  4. Đặt `spring.profiles.active` mặc định an toàn hơn hoặc đảm bảo container `prod` luôn fail-fast nếu cấu hình thiếu.
- **Tiêu chí nghiệm thu:** Truy cập `/api/v1/swagger-ui.html` ở profile `prod` trả `403`/`404`; gửi `X-Forwarded-For` giả không bypass được rate limit; bắn 100 request/phút vào `/admissions/predict` bị chặn `429 Too Many Requests`.

### `SEC-6`: Android Security & Anti-Cheat Hardening [x]
- **Vấn đề thực tế:**
  - `ApiClient.java` (dòng 51–55) bật `HttpLoggingInterceptor.Level.BODY` cho cả bản Release (lộ token, mật khẩu, nội dung đề ra Logcat).
  - `AuthRepository.java` (dòng 53–95, 132–153) tạo token giả `offline-access-*` và trả `Resource.success` khi login/register bị `401`/`400`/`409` hoặc lỗi mạng.
  - `ApiClient.java` (dòng 112–138) và `UserRoleHelper.java` (dòng 24–43) lưu JWT và `user_role` plaintext trong `SharedPreferences("vsat_prefs")`; chưa nối `OkHttp Authenticator` cho `AuthApi.refreshToken`; `ProfileFragment.java` logout không gọi API backend.
  - `OfflineExamRepository.java` (dòng 42–45, 350–355, 444–531) hardcode khóa AES `"VSAT_COMPASS_KEY"`, fallback XOR `0x5A`, lưu file `.mp3` giải mã trong `cacheDir` không xóa, và lưu đáp án trong bundle offline.
  - `AndroidManifest.xml` (dòng 12–13) bật `allowBackup="true"` (với file rule mẫu còn TODO) và `usesCleartextTraffic="true"`.
  - `OfflineDemoDataHelper.java` (dòng 17–87) trả dữ liệu giả ở bản Release khi offline; `ExamDetailActivity.java` (dòng 55–64) không truyền extra `exam_mode` nên `FLAG_SECURE` và `ProctoringMonitor` không kích hoạt ở đề thi thông thường; `app/src/main/assets/sample_*.json` chứa sẵn 126 đáp án & lời giải plaintext trong bản Release.
- **Công việc cần làm:**
  1. Trong `ApiClient.java`: đặt `HttpLoggingInterceptor.Level.NONE` khi `!BuildConfig.DEBUG`. Chuyển sang `EncryptedSharedPreferences` (AndroidX Security Crypto / Android Keystore) để lưu `access_token`, `refresh_token`, và `user_role`. Gắn `OkHttp Authenticator` tự gọi `refreshToken()` khi `401` (nếu refresh fail thì xóa phiên và đẩy về `LoginActivity`).
  2. Trong `ProfileFragment.java`: khi đăng xuất, gọi `AuthRepository.logout()` để thu hồi refresh token trên server trước khi xóa local prefs.
  3. Trong `AuthRepository.java`: xóa cơ chế tự sinh `offline-access-*` khi login/register thất bại! Chỉ cho phép vào chế độ xem bài đã tải offline thông qua nút/luồng riêng nếu **user đã từng đăng nhập hợp lệ trước đó trên thiết bị** và phiên local còn hạn.
  4. Trong `AndroidManifest.xml`: đặt `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, tạo `res/xml/network_security_config.xml` (chỉ cho phép cleartext tới `10.0.2.2` / `localhost` ở bản `debug`, ép HTTPS + cân nhắc Certificate Pinning ở `release`).
  5. Bảo vệ gói offline `.vsa` (`OfflineExamRepository.java`):
     - Bỏ khóa cứng `"VSAT_COMPASS_KEY"` và fallback XOR `0x5A`. Sinh khóa AES ngẫu nhiên per-device lưu trong Android Keystore (`MasterKey`) để mã hóa cache offline cục bộ; **không tải sẵn đáp án/lời giải về máy trước khi nộp bài** (chỉ tải đáp án khi server xác nhận `answersReleased = true` sau khi nộp).
     - Xóa file `.mp3` tạm trong `cacheDir` ngay khi `ExamSessionActivity` kết thúc / `onDestroy()`.
  6. Chặn `OfflineDemoDataHelper` bằng `BuildConfig.DEBUG` (nếu `!BuildConfig.DEBUG` trả trạng thái offline/lỗi kết nối chuẩn thay vì số liệu user/doanh thu giả).
  7. Truyền đúng `exam_mode` từ `ExamDetailActivity` sang `ExamSessionActivity`; bật `FLAG_SECURE` mặc định cho mọi bài thi chính thức/trả phí.
  8. Với `sample_*.json` trong `assets/`: tách vào `src/debug/assets/` hoặc chỉ giữ 1 gói demo dùng thử miễn phí đã bỏ bớt logic fallback thay thế cho thi thật, tránh học sinh dùng chế độ local gian lận.
- **Tiêu chí nghiệm thu:** Chạy bản `release` trên thiết bị/emulator: Logcat không in HTTP body/header; nhập sai mật khẩu báo lỗi thật; `adb backup` không trích xuất được token; mở màn hình thi không chụp được ảnh màn hình (`FLAG_SECURE`).

---

## SECTION 2: PHASE 2 — TÍNH NĂNG THƯƠNG MẠI, TÀI KHOẢN, MEDIA & HOÀN THIỆN UX (Tuần 3–6)

> **Mục tiêu:** Xây dựng năng lực thu tiền (Monetization), hoàn thiện vòng đời tài khoản đạt chuẩn App Store/Google Play, nâng cấp lưu trữ Media an toàn, và sửa toàn bộ các màn hình stub/chưa responsive trên Web & Android.

### `MON-1`: Backend Entitlements & Pricing Engine [x]
- **Vấn đề thực tế:** Schema database tại `V0__base_schema.sql` (dòng 66, 591–663) đã có `wallets`, `packages`, `package_exams`, `transactions`, `user_exam_access` và enum `exam_pricing_type` (`FREE`, `PAID`, `PACKAGE`), nhưng chưa có bất kỳ code Java nào; `AdminExamServiceImpl.java` (dòng 981–1002) chặn cứng chỉ cho phép `FREE` và `price = 0`; `AdminDashboardServiceImpl.java` (dòng 47–48) hardcode `revenueToday(0L)`.
- **Công việc cần làm:**
  1. Tạo JPA Entities, Repositories, DTOs và Services cho `Package`, `PackageExam`, `Transaction`, `UserExamAccess` (cân nhắc giữ hoặc bỏ `Wallet` nếu bán trực tiếp theo gói/đề để giảm rủi ro pháp lý về ví điện tử).
  2. Gỡ bỏ chặn cứng `FREE`/`price=0` ở `AdminExamServiceImpl.java`; cho phép Admin cấu hình giá bán lẻ (`PAID`) hoặc gắn vào gói ôn thi (`PACKAGE`, thời hạn 30/90/180 ngày hoặc theo kỳ thi 2026).
  3. Cập nhật `ExamServiceImpl.java`:
     - `GET /exams` và `GET /exams/{id}` hiển thị danh sách đề `PUBLISHED` kèm thông tin `pricingType`, `price`, `hasAccess` (đã mua hay chưa), nhưng **chỉ trả câu hỏi/download bundle khi `FREE` hoặc `hasAccess == true`**.
  4. Tạo bảng/chính sách phân quyền theo gói (ví dụ: Free giới hạn X lượt AI/ngày + đề mẫu; Pro/VIP mở toàn bộ kho đề + lượt AI cao hơn).
  5. Nối `AdminDashboardServiceImpl.java` tính `revenueToday` và `errorTickets` thật từ `TransactionRepository` và `TicketRepository`.
- **Tiêu chí nghiệm thu:** Admin tạo được đề `PAID` giá 50.000đ và gói `PACKAGE` 199.000đ; user chưa mua thấy giá & nút mua nhưng gọi `/sessions/start` bị `403`; user có bản ghi `user_exam_access` hợp lệ vào thi bình thường.

### `MON-2`: Tích hợp Cổng Thanh toán Web (Chặng A — VietQR Tự động / VNPay) [x]
- **Lựa chọn khuyến nghị:** Tích hợp **VietQR tự động qua SePay / Casso** (chi phí cực thấp, nhận tiền trực tiếp về tài khoản ngân hàng, tỷ lệ thanh toán thành công của học sinh/phụ huynh Việt Nam rất cao) và/hoặc **VNPay / MoMo** cho thẻ nội địa/ví.
- **Công việc cần làm:**
  1. Thiết kế luồng Checkout (`POST /api/v1/payments/orders`): tạo `Transaction` trạng thái `PENDING` với mã đơn hàng duy nhất (ví dụ `VSAT26xxxxxx`), sinh QR code VietQR kèm số tiền và nội dung chuyển khoản chuẩn hóa, đặt TTL hết hạn (15 phút).
  2. Xây dựng Webhook nhận biến động số dư (`POST /api/v1/payments/webhook/{provider}`):
     - Xác thực chữ ký HMAC / API Key của cổng thanh toán + IP allowlist (nếu có).
     - Xử lý **idempotent** (khóa dòng `Transaction` bằng `PESSIMISTIC_WRITE` hoặc unique `provider_tx_id`) để chống cộng quyền 2 lần khi webhook gửi lặp.
     - Kiểm tra số tiền khớp đơn hàng → cập nhật `SUCCESS` → tạo `UserExamAccess` cho toàn bộ đề trong gói hoặc đề lẻ.
  3. Tạo endpoint polling trạng thái đơn (`GET /api/v1/payments/orders/{orderCode}`) hoặc SSE/WebSocket để giao diện Web tự động báo "Thanh toán thành công" sau 3–5 giây.
  4. Tạo trang **Quản lý Đơn hàng & Đối soát** trên Web Admin (xem giao dịch, duyệt/cấp quyền thủ công kèm lý do vào `audit_logs` khi khách chuyển sai nội dung).
- **Tiêu chí nghiệm thu:** Thanh toán thử 1 đơn hàng bằng webhook giả lập hợp lệ → đơn chuyển `SUCCESS`, quyền thi được mở ngay; gửi lại cùng webhook lần 2 không tạo trùng quyền; webhook sai chữ ký bị `401`/`403`.

### `MON-3`: Google Play Billing cho Android (Chặng B — Nộp Google Play) [ ]
- **Lưu ý chính sách Google Play:** Nếu ứng dụng Android bán nội dung số mở khóa trực tiếp trong app (đề thi, gói VIP), Google Play bắt buộc dùng **Google Play Billing** (hoặc app chỉ đóng vai trò companion reader cho tài khoản đã mua ngoài web nếu tuân thủ chặt quy định Reader/Multi-platform, không gắn link thanh toán ngoài trong app).
- **Công việc cần làm:**
  1. Thêm `com.android.billingclient:billing` vào `gradle/libs.versions.toml` và `app/build.gradle.kts`.
  2. Đồng bộ SKU sản phẩm giữa Google Play Console và bảng `packages` trong Backend (`google_play_product_id`).
  3. Tạo endpoint `POST /api/v1/payments/google-play/verify`: Backend gọi Google Play Developer API (`purchases.products.get` / `subscriptionsv2.get`) bằng Service Account để xác thực `purchaseToken`, kiểm tra idempotency theo `orderId`/`purchaseToken`, cấp `UserExamAccess`, rồi mới gọi `acknowledgePurchase()`.
- **Tiêu chí nghiệm thu:** Kiểm thử thành công với License Tester trên Google Play Console (Internal Testing track); purchase token giả hoặc đã dùng bị backend từ chối.

### `AUTH-1`: Hoàn thiện Vòng đời Tài khoản Chuẩn Thương mại (Backend + Web + Android) [x]
- **Vấn đề thực tế:** Hiện tại chưa có API/UI Quên mật khẩu, Xác thực email, Đăng nhập Google, và **Xóa tài khoản** (bắt buộc bởi Google Play). `AuthRequest.java` (dòng 52–71) mới có 2 DTO `ForgotPassword` & `ResetPassword` chưa dùng.
- **Công việc cần làm:**
  1. Tích hợp dịch vụ gửi email giao dịch (**Resend** / **AWS SES** / **SMTP** với SPF/DKIM/DMARC chuẩn) trong Backend.
  2. **Quên mật khẩu & Đặt lại mật khẩu:** Tạo bảng `password_reset_tokens` (lưu hash token, hết hạn 15 phút, dùng 1 lần, rate limit theo email & IP) và triển khai `POST /auth/forgot-password`, `POST /auth/reset-password` cùng giao diện trên cả Web và Android (thay hộp thoại tĩnh `support@vsat-compass.vn` ở `LoginActivity.java:86-92`).
  3. **Xác thực Email:** Gửi mã OTP 6 số hoặc link xác thực khi đăng ký (`users.email_verified = true`), chặn mua hàng hoặc thi giải thưởng nếu chưa xác thực email.
  4. **Đăng nhập Google (OAuth2 / Google Sign-In):** Bổ sung xác thực Google ID Token phía backend (`POST /auth/google`), tích hợp Credential Manager trên Android (gỡ Toast *"sẽ sớm ra mắt"* ở `LoginActivity.java:42-43`) và nút Sign in with Google trên Web.
  5. **Xóa tài khoản tự phục vụ (`DELETE /api/v1/auth/me`):** Yêu cầu nhập lại mật khẩu (hoặc re-auth token), thu hồi toàn bộ refresh tokens, ẩn danh hóa PII (`email`, `full_name`, `phone`) hoặc xóa mềm + lên lịch xóa vĩnh viễn sau 30 ngày, đồng thời tạo nút **"Xóa tài khoản"** rõ ràng trong `ProfileFragment` / `SettingsActivity` (Android) và trang Profile trên Web.
- **Tiêu chí nghiệm thu:** Người dùng tự đăng ký → nhận OTP email → xác thực → quên mật khẩu đặt lại được → đăng nhập Google thành công → tự xóa tài khoản và không thể đăng nhập lại bằng thông tin cũ.

### `MEDIA-1`: Object Storage (Cloudflare R2 / AWS S3) & Bảo vệ Audio Thi [x]
- **Vấn đề thực tế:** Hệ thống chưa có upload/lưu trữ ảnh và audio (`imageUrl`/`audioUrl` chỉ lưu chuỗi URL trần không validate), lộ URL audio gốc khiến giới hạn `maxPlays` (`AudioPlays`) dễ bị vượt qua; `QuestionImportServiceImpl.java` cho phép file 10MB nhưng Spring Boot mặc định `max-file-size = 1MB`.
- **Công việc cần làm:**
  1. Tích hợp **Cloudflare R2** (khuyến nghị vì miễn phí egress băng thông) hoặc **AWS S3** qua AWS SDK v2.
  2. Tạo endpoint `POST /api/v1/admin/media/upload` (và `collaborator`): kiểm tra magic bytes/MIME (`image/png`, `image/jpeg`, `image/webp`, `audio/mpeg`), giới hạn dung lượng, đặt `spring.servlet.multipart.max-file-size: 10MB` và `max-request-size: 15MB` trong `application.yml`.
  3. Validate URL khi tạo/sửa câu hỏi và profile: chỉ chấp nhận `https://` thuộc domain CDN/R2 cho phép (chặn `javascript:`, SSRF URLs).
  4. Bảo vệ file nghe bài thi:
     - Lưu `audioObjectKey` (private bucket) thay vì public URL cho đề thi có giới hạn lượt nghe.
     - Khi thí sinh bấm phát và `POST /sessions/{id}/audio-plays` thành công, server trả về **Presigned URL ngắn hạn** (TTL 2–3 phút) hoặc stream qua proxy kiểm soát lượt phát.
- **Tiêu chí nghiệm thu:** Upload ảnh đề toán & file nghe `.mp3` > 2MB thành công từ Web Admin; import `.xlsx` 5MB không bị lỗi 1MB limit; audio đề thi không truy cập được trực tiếp bằng link tĩnh ngoài phiên thi hợp lệ.

### `WEB-1`: Hoàn thiện Web Admin & Student CBT (Responsive + Chống Mock Data) [x]
- **Vấn đề thực tế:** Web chưa có URL router (`App.tsx` dùng state nên F5 mất trang); `Dashboard/index.tsx` hiển thị KPI giả (`questions.length * 15`, `"12,850"`) và link sai `'student-cbt'` thay vì `'student-lobby'`; `Settings/index.tsx` bấm Lưu không gọi API; `Header.tsx` hardcode `'Ths. Nguyễn Văn An'`, `'Backend: Online'`; layout khóa cứng `pl-[260px]` hỏng trên mobile; `api.ts` chứa hàng trăm dòng mock fallback âm thầm trả dữ liệu giả khi API lỗi; chưa có Landing Page, Bảng giá, Đăng ký, Pháp lý, ErrorBoundary hay unit test runner.
- **Công việc cần làm:**
  1. **Routing & Kiến trúc:** Cài `react-router-dom`, chuẩn hóa routes (`/`, `/pricing`, `/login`, `/register`, `/forgot-password`, `/privacy`, `/terms`, `/student/*`, `/admin/*`), thêm React `ErrorBoundary` toàn cục và trang 404.
  2. **Public Pages & SEO:** Tạo Landing Page giới thiệu V-SAT Compass, trang Bảng giá/Gói ôn thi, trang Đăng ký học viên, trang Điều khoản sử dụng & Chính sách bảo mật; cập nhật `web-admin/index.html` (meta description, Open Graph, favicon), thêm `robots.txt` và `sitemap.xml`, self-host hoặc tối ưu font chữ.
  3. **Responsive Mobile/Tablet cho Student CBT:** Sửa layout trong `App.tsx`, `Sidebar.tsx`, `Header.tsx` (dùng drawer ẩn/hiện trên màn nhỏ thay vì `pl-[260px]` cố định) và tối ưu giao diện làm bài `StudentCBTWorkspace` trên màn hình 360px–430px (khắc phục khoảng trống chưa có iOS).
  4. **Dọn sạch dữ liệu giả & Stub:**
     - Gỡ bỏ silent fallback mock data trong `api.ts` ở bản production (hiển thị banner lỗi + nút Thử lại thay vì trả đề thi/user giả). Thay thế toàn bộ `alert()`/`confirm()` bằng Toast/Modal UI đồng bộ.
     - Sửa `Dashboard/index.tsx` gọi thật `GET /admin/stats`, sửa link `'student-cbt'` → `'student-lobby'`.
     - Sửa `Header.tsx` hiển thị tên/avatar thật từ `/auth/me`, trạng thái kết nối thật, nối chức năng tìm kiếm & thông báo (hoặc ẩn icon chưa triển khai).
     - Nối API thật cho `Settings/index.tsx` (hoặc chuyển sang cấu hình profile/bảo mật cá nhân) và sửa text `"7 môn"` thành `"8 môn"`.
  5. **Automated Frontend Tests:** Cài `vitest` + `@testing-library/react`, chuyển `MathView.test.ts` và `reviewQueue.test.ts` vào `npm test`, thêm test cho luồng Login, Logout và StudentCBT. Chuyển `@types/katex` sang `devDependencies`.
- **Tiêu chí nghiệm thu:** Chạy `npm test`, `npm run lint`, `npm run build` đều PASS; F5 trên mọi trang giữ nguyên route; kiểm tra trên viewport iPhone (390x844) làm bài thi trọn vẹn không vỡ layout; ngắt kết nối API hiện thông báo lỗi rõ ràng thay vì dữ liệu mock.

### `MOB-1`: Google Play Store Compliance & Hoàn thiện Android App [~] *(Đã xong phần code lõi: `applicationId = vn.vsatcompass.app`, Dark Mode + KaTeX động, Edge-to-Edge API 36, Delete Account, Privacy/ToS NĐ 13, Auth/Commerce VietQR, chuẩn hóa tiếng Việt; còn tách flavor `student` & CI `bundleRelease` `.aab` ký số khi chuẩn bị nộp Store)*
- **Vấn đề thực tế:** `applicationId` là `com.example.v_sat_compass` (Google Play cấm tuyệt đối); thiếu Privacy Policy/ToS trong app; `proguard-rules.pro:17` comment `SourceFile,LineNumberTable`; chưa có CI build `.aab`; `values-night/themes.xml` để trống và `KaTeXHelper.java` hardcode màu chữ `#212121`; `EdgeToEdge` chưa xử lý cho `targetSdk = 36`; Admin screens đóng gói chung vào app học sinh; nhiều chuỗi tiếng Việt không dấu & tính năng stub (Share, Bookmark).
- **Công việc cần làm:**
  1. **Đổi Package / Application ID:** Đổi `applicationId` (và `namespace` nếu cần) trong `app/build.gradle.kts` sang định danh thương mại chính thức (ví dụ `vn.vsatcompass.app`); cập nhật `app/proguard-rules.pro` (dòng 30, 38) và bỏ comment `-keepattributes SourceFile,LineNumberTable`. Nâng `versionName = "1.0.0"`.
  2. **Tách Flavor `student` vs `admin`:** Dùng `productFlavors` trong `app/build.gradle.kts` để bản phát hành lên Google Play (`studentRelease`) chỉ chứa tính năng học sinh, không đóng gói Admin/Collaborator screens vào APK/AAB công khai.
  3. **Tuân thủ Android 15/16 (`targetSdk = 36`) & Dark Mode:** Bật `EdgeToEdge.enable(this)` + xử lý `WindowInsetsCompat` ở các Activity chính; hoàn thiện `values-night/themes.xml` hoặc khóa nhất quán Light theme cho màn hình thi + chỉnh `KaTeXHelper.java` hỗ trợ màu động theo theme (tránh chữ đen trên nền đen).
  4. **Tuân thủ Store & Hoàn thiện UX:** Thêm liên kết **Chính sách bảo mật**, **Điều khoản sử dụng**, và nút **Xóa tài khoản** trong `ProfileFragment` / `SettingsActivity`; hoàn thiện Share đề qua `Intent.ACTION_SEND`; lưu Bookmark lên backend hoặc Room/EncryptedPrefs; chuẩn hóa toàn bộ chuỗi tiếng Việt có dấu vào `strings.xml` (xóa chuỗi `"Chi tiết câu hỏi sẽ có ở C1.3-C"` tại `strings.xml:127`).
  5. **Release Pipeline `.aab`:** Cấu hình job `bundleRelease` trong `.github/workflows/ci.yml` dùng keystore mã hóa qua GitHub Secrets (fail build nếu thiếu signing config ở bản release thay vì sinh file không ký).
- **Tiêu chí nghiệm thu:** Xuất thành công `app-student-release.aab` đã ký số bằng `applicationId` mới; kiểm tra trên thiết bị Android 15/16 (bật cả Dark Mode) không bị che UI bởi thanh điều hướng hay mất chữ KaTeX.

---

## SECTION 3: PHASE 3 — HẠ TẦNG PRODUCTION, KHẢ NĂNG CHỊU TẢI & GIÁM SÁT (Tuần 7–8)

> **Mục tiêu:** Loại bỏ điểm nghẽn Render/Neon Free Tier, gia cố cấu hình Docker/Nginx/Backup, lắp hệ thống giám sát sự cố và chứng minh khả năng chịu tải 200–500 thí sinh thi đồng thời.

### `OPS-1`: Di dời khỏi Free Tier sang Hạ tầng Production Ổn định [ ]
- **Vấn đề thực tế:** Theo `docs/DEPLOY_RUNBOOK.md`, API đang chạy Render Free Tier (512MB RAM, 0.1 vCPU, ngủ sau 15 phút, cold start 60–90s, lỗi 500 trong 3–5 phút warm-up) + Neon Free (0.5GB, auto-suspend). Hạ tầng này không thể phục vụ người dùng trả phí hay ca thi tập trung.
- **Công việc cần làm:**
  1. Thuê **VPS Cloud Việt Nam / Singapore** (tối thiểu 2–4 vCPU, 4–8GB RAM, ổ cứng NVMe — ví dụ Viettel/FPT/Vultr/DigitalOcean/Hetzner Singapore) hoặc nâng cấp Cloud Managed (Render Starter/Standard + Neon Launch). Nếu dùng Linux Home Server theo `docs/LINUX_HOME_SERVER_ROADMAP.md`, cần đồng bộ lại toàn bộ tên container/port bị lệch và có kế hoạch dự phòng mất điện/mạng.
  2. Đăng ký tên miền chính thức (ví dụ `vsatcompass.vn`, `api.vsatcompass.vn`), cấu hình DNS qua **Cloudflare** (bật SSL Full Strict, WAF cơ bản, DDoS protection, caching static assets).
  3. Cập nhật `BASE_URL_CLOUD` trong `app/build.gradle.kts` sang domain chính thức (xóa private LAN IP `192.168.1.240` khỏi release `BuildConfig`).

### `OPS-2`: Hardening Docker Compose, Nginx, CI/CD & Backup [x] *(Đã hoàn thành: `docker-compose.prod.yml` bắt buộc secrets & Redis `--requirepass`, non-root API & `nginx-unprivileged` + `nginx-security-headers.conf` CSP/proxy + `/healthz`, `backup-db.sh` hỗ trợ `age`/`gpg` + `mediadata` + `load_env_file`, `health-monitor.sh` `flock` + cooldown, CI chạy Postgres 17 + Redis 7 IT + `bootJar` + `shellcheck` + `nginx -t`)*
- **Vấn đề thực tế:**
  - `docker-compose.prod.yml` chứa fallback `change_me_in_production` và `JWT_SECRET` cứng; Redis không có mật khẩu; chỉ Redis có resource limit; `web` dùng `dockerfile_inline` ghi đè mất `web-admin/nginx-spa.conf` (mất toàn bộ security headers & thiếu `/api/v1` proxy), đồng thời mở port `0.0.0.0:8088` và không có `healthcheck`.
  - `VSAT/vsat-compass-api/Dockerfile` & `web-admin/Dockerfile` chạy bằng user `root`; Java version lệch giữa Java 17 (`ci.yml`, `Dockerfile`) và Java 21 (`auto-acceptance.yml`).
  - `ops/scripts/backup-db.sh` đẩy file `.sql.gz` **không mã hóa** lên Google Drive; `health-monitor.sh` có nguy cơ restart loop mỗi 2 phút và spam cảnh báo đĩa.
- **Công việc cần làm:**
  1. **Sửa `docker-compose.prod.yml`:**
     - Thay thế fallback secrets bằng cú pháp bắt buộc `${DB_PASSWORD:?DB_PASSWORD is required}` và `${JWT_SECRET:?JWT_SECRET is required}`.
     - Bật `--requirepass ${REDIS_PASSWORD:?REDIS_PASSWORD is required}` cho `redis` và truyền `SPRING_DATA_REDIS_PASSWORD` vào `api`.
     - Thêm `deploy.resources.limits` (memory & cpus) cho `postgres`, `api`, `web`.
     - Chuyển `web` build từ `web-admin/Dockerfile` (dùng `nginx-spa.conf`), thêm `healthcheck` cho `web`, đổi `depends_on.api.condition: service_healthy`, và bind `127.0.0.1:${WEB_PORT:-8088}:80`.
  2. **Gia cố `web-admin/nginx-spa.conf`:**
     - Bổ sung `Content-Security-Policy`, `Strict-Transport-Security`, `Permissions-Policy`, bỏ `X-XSS-Protection` đã lỗi thời.
     - Khắc phục lỗi `add_header` trong `location /assets/` làm mất security headers của `server` block (dùng `include` file security headers chung cho các block cần `add_header`).
     - Đặt `Cache-Control: no-cache, no-store, must-revalidate` cho `index.html` và cấu hình reverse proxy `location /api/v1/` trỏ tới `http://api:8080/api/v1/` (kèm forward IP thực).
  3. **Container & CI Security:** Chuyển `Dockerfile` của API và Web sang chạy non-root `USER`; thống nhất một phiên bản Java LTS (Java 21 hoặc Java 17) toàn dự án; thêm `gitleaks`, `npm audit`, `Trivy` (scan image), và `docker compose build` vào `.github/workflows/ci.yml`.
  4. **Gia cố Backup & Monitoring Scripts (`ops/scripts/`):**
     - Trong `backup-db.sh`: mã hóa bản dump bằng `age` hoặc `gpg` trước khi `rclone copy` lên cloud; kiểm tra `gzip -t` và định kỳ chạy diễn tập restore sang DB test để xác nhận backup đọc được.
     - Trong `health-monitor.sh`: kiểm tra đủ `vsat-postgres`, `vsat-redis`, `vsat-api`, `vsat-web`; thêm cơ chế cooldown/max-retries tránh restart loop; bỏ ghi file cố định ở `/tmp/`.

### `OPS-3`: Observability, Audit Trail & Error Tracking [~] *(Đã hoàn thành `AuditLogService` ghi thực vào `audit_logs` + `GET /admin/audit-logs` & giao diện Web Admin `SUPER_ADMIN`; còn tích hợp Sentry, Crashlytics & Prometheus/Grafana khi lên VPS production)*
- **Vấn đề thực tế:** Chưa có Sentry/Crashlytics (Web & Android), chưa có APM/Prometheus metrics, log API dạng plain-text không có `requestId`, và bảng `audit_logs` trong DB chưa được ghi dữ liệu.
- **Công việc cần làm:**
  1. **Error Tracking & Crash Reporting:** Tích hợp **Sentry** cho Backend Spring Boot + Web React (kèm upload source maps để đọc stack trace thật) và **Firebase Crashlytics + Analytics + FCM** cho Android.
  2. **Structured Logging & Metrics:** Cấu hình Logback xuất JSON (hoặc pattern có `MDC requestId`, `userId`) cho API; bật `micrometer-registry-prometheus` + `spring-boot-starter-actuator` (chỉ mở `/actuator/prometheus` trong mạng nội bộ cho Prometheus/Grafana thu thập JVM heap, Hikari pool, HTTP latency, Redis hit ratio).
  3. **Ghi `audit_logs` thật:** Bổ sung `AuditLogService` ghi lại mọi hành động nhạy cảm: đăng nhập Admin thất bại/thành công, khóa/mở khóa/đổi role user, duyệt/gỡ/publish đề thi, cấp quyền thanh toán thủ công, xuất danh sách phiên thi.

### `OPS-4`: Performance, Concurrency & Load Testing [~] *(Đã hoàn thành chống farm điểm Leaderboard ở tầng DB + loại bỏ N+1 hot-path + `publicExamBundle` Redis cache & `transactionAware()`; còn chạy k6 load test 200–500 CCU trên môi trường Staging/VPS)*
- **Vấn đề thực tế:** `LeaderboardServiceImpl.java` (dòng 70) và `ExamSessionRepository.java` (dòng 68–77) quét toàn bộ phiên nộp bài của mọi user (cho phép thi lại 1 đề để farm điểm), nạp toàn bộ user vào RAM để sort; Hikari pool mặc định 5 connections không đủ tải cao.
- **Công việc cần làm:**
  1. Sửa logic `LeaderboardServiceImpl`: chỉ lấy **điểm cao nhất (hoặc lần thi đầu tiên) cho mỗi cặp `(user_id, exam_id)`** bằng native/JPQL query có `LIMIT/OFFSET` ở tầng DB và cache trên Redis (TTL 5–15 phút).
  2. Tăng `DB_POOL_MAX_SIZE` lên `20–25` tương xứng với cấu hình Postgres mới; rà soát index cho các truy vấn thường xuyên (`exam_sessions`, `user_exam_access`, `transactions`).
  3. Viết kịch bản Load Test bằng **k6** mô phỏng 300–500 thí sinh vào phòng thi đồng thời (Login → Start Session → Load Questions → Auto-save Answer → Submit đồng loạt).
- **Tiêu chí nghiệm thu:** Chạy k6 đạt `p95 < 500ms`, tỷ lệ lỗi `5xx = 0%`, CPU/RAM ổn định dưới 75% và không cạn kiệt Hikari pool.

---

## SECTION 4: PHASE 4 — NỘI DUNG, PHÁP LÝ & QUY TRÌNH GO-LIVE (Tuần 8–10)

### `CONT-1`: Chuẩn hóa Kho đề, Biểu điểm & Bản quyền Nội dung [ ]
- **Vấn đề thực tế:** Migrations hiện có 0 câu hỏi thật, 0 đề thi thật và biểu điểm đang gắn nhãn nháp `VSAT_2026_DRAFT_SPEC_150` (`V8__backfill_legacy_data.sql`).
- **Công việc cần làm:**
  1. Xác nhận chính thức công thức chấm điểm phân tầng thang 150 của kỳ thi V-SAT hiện hành (sửa/thay thế profile nháp `VSAT_2026_DRAFT_SPEC_150` bằng profile chuẩn được kiểm chứng).
  2. Biên soạn/nhập liệu tối thiểu **1–2 đề thi thử chuẩn V-SAT có lời giải chi tiết + audio** cho các môn chủ lực (Toán, Tiếng Anh, Vật lí, Hóa học, Ngữ văn...) kèm danh mục chủ đề (`topics`/`subtopics`) để tính năng thống kê điểm yếu hoạt động thực chất.
  3. Cập nhật dữ liệu `admission_benchmarks` theo mùa tuyển sinh mới nhất của các trường đại học sử dụng điểm V-SAT.
  4. Rà soát bản quyền toàn bộ câu hỏi/ngữ liệu đọc hiểu/audio (tự biên soạn hoặc ký hợp đồng tác quyền với giáo viên/đối tác) trước khi bán thương mại.

### `LEG-1`: Pháp lý, Sở hữu trí tuệ & Vận hành Doanh nghiệp [ ]
- **Vấn đề thực tế:** `README.md` gắn badge `license-MIT` và ghi *"mục đích học thuật"*, trong khi repo không có file `LICENSE`; chưa có điều khoản bảo vệ dữ liệu cá nhân theo quy định Việt Nam; chưa có phương án hóa đơn/thuế khi thu tiền.
- **Công việc cần làm:**
  1. Xác định rõ bản quyền mã nguồn (thay badge MIT trên `README.md` bằng Proprietary/Commercial nếu kinh doanh sản phẩm đóng, hoặc bổ sung `LICENSE` tương ứng).
  2. Hoàn thiện **Chính sách bảo mật (Privacy Policy)** và **Điều khoản sử dụng (Terms of Service)** tuân thủ **Nghị định 13/2023/NĐ-CP** về bảo vệ dữ liệu cá nhân (mục đích thu thập, quyền xóa dữ liệu, chính sách hoàn tiền/hủy gói).
  3. Đăng ký Hộ kinh doanh / Công ty (và thông báo website/ứng dụng TMĐT với Bộ Công Thương nếu triển khai sàn/bán hàng trực tuyến theo quy định hiện hành), kết nối xuất hóa đơn điện tử khi thu tiền qua cổng thanh toán.

### `LAUNCH-1`: Quy trình Tung sản phẩm Theo Giai đoạn [ ]
1. **Tuần 8 — Closed Beta (50–100 học sinh miễn phí):** Phát hành trên Staging/Prod mới, theo dõi Sentry, Crashlytics, tỷ lệ hoàn thành bài thi và thu thập phản hồi UX trên cả điện thoại & máy tính.
2. **Tuần 9 — Soft Launch Web-first (Chặng A):** Mở cổng thanh toán VietQR/VNPay trên Web, chạy thử nghiệm bán gói cho nhóm học sinh đầu tiên hoặc đối tác trung tâm luyện thi.
3. **Tuần 10 — Public Launch & Google Play (Chặng B):** Nộp bản `.aab` (`studentRelease`) lên Google Play (Internal → Closed Testing theo yêu cầu tài khoản cá nhân mới của Google nếu áp dụng → Production Staged Rollout 10% → 50% → 100%).

---

## SECTION 5: DỰ TOÁN CHI PHÍ VẬN HÀNH TỐI THIỂU & RELEASE GATES (CHECKLIST GO/NO-GO)

### 5.1. Ước lượng Chi phí Hạ tầng Khởi đầu (Quy mô ~1.000–5.000 MAU / 200–500 CCU)

| Hạng mục | Giải pháp đề xuất | Chi phí ước tính / tháng | Ghi chú |
|---|---|---|---|
| **Máy chủ App + DB + Redis** | 1–2 VPS (4 vCPU, 8GB RAM, NVMe) hoặc Managed DB + App | ~\$20 – \$45 | Có thể tách DB sang Managed Postgres khi doanh thu tăng |
| **Lưu trữ Media (Ảnh/Audio)** | Cloudflare R2 (10GB đầu miễn phí, 0đ egress) | \$0 – \$5 | Không tốn phí băng thông tải audio/ảnh đề thi |
| **Email Giao dịch (OTP/Reset)** | Resend / AWS SES | \$0 – \$10 | Resend free 3.000 email/tháng; SES \$0.10/1.000 email |
| **Tên miền & CDN/SSL** | Domain `.vn`/`.com` + Cloudflare Free | ~\$1 – \$3 (chia tháng) | Bảo vệ DDoS cơ bản + HTTPS |
| **Sentry & Firebase Crashlytics** | Tier miễn phí giai đoạn đầu | \$0 | Nâng gói khi lượng event vượt quota |
| **LLM API (`/ai/explain`)** | Gemini Flash / Flash-Lite + Redis Cache + Quota | ~\$5 – \$20 (tùy traffic) | Bắt buộc có quota/ngày để khóa trần chi phí |
| **Cổng thanh toán** | SePay/VietQR hoặc VNPay/MoMo | Theo gói/phí % GD | SePay gói cơ bản hoặc phí % giao dịch VNPay |
| **TỔNG DỰ KIẾN** | | **~\$26 – \$83 / tháng** | *(Khoảng 650.000 – 2.100.000 VNĐ/tháng)* |

*(Chưa tính chi phí đăng ký Google Play Developer \$25 một lần và chi phí biên soạn/bản quyền ngân hàng đề thi).*

### 5.2. Checklist Release Gates (Go / No-Go trước khi Mở bán)

#### Gate 1 — Đủ điều kiện Closed Beta (Hoàn thành Phase 1)
- [x] Web bundle production không chứa bất kỳ mật khẩu/email mẫu hay logic auto-login nào (`SEC-1`).
- [x] Refresh token không dùng thay được access token; khóa user có hiệu lực ngay lập tức (`SEC-2`).
- [x] `POST /sessions/start` & submit kiểm tra chặt trạng thái đề, quyền truy cập, ca thi và thời gian phía server (`SEC-3`).
- [x] `/ai/explain` & `/practice/grade` không làm lộ đáp án trong khi thi; không còn `@Transactional` giữ DB connection khi gọi LLM (`SEC-4`).
- [x] Swagger tắt ở `prod`; rate limit chạy Redis/cache có TTL và không tin header `X-Forwarded-For` giả (`SEC-5`).
- [x] Android release tắt log HTTP body, bỏ offline login bypass, dùng `EncryptedSharedPreferences`, tắt `allowBackup` & `usesCleartextTraffic`, kích hoạt `FLAG_SECURE` (`SEC-6`).

#### Gate 2 — Đủ điều kiện Soft Launch Thu tiền (Hoàn thành Phase 2)
- [x] Giao dịch thanh toán thành công tự động mở khóa gói/đề (`user_exam_access`) an toàn & idempotent (`MON-1`, `MON-2`).
- [x] Có đầy đủ Quên mật khẩu, Xác thực email, Đăng nhập Google và Xóa tài khoản (`AUTH-1`).
- [x] Ảnh và audio lưu trên Object Storage với signed URL / bảo vệ lượt nghe (`MEDIA-1`).
- [x] Web Student CBT responsive tốt trên điện thoại iOS/Android; bỏ toàn bộ KPI giả và fallback mock im lặng (`WEB-1`).
- [x] Đầy đủ Public/Legal (`/`, `/pricing`, `/privacy`, `/terms`), Commercial Auth UI, VietQR Checkout + Polling, Admin Packages / Transactions / Audit Logs & Vitest/RTL test suite (`MON-1`, `MON-2`, `AUTH-1`, `WEB-1`).

#### Gate 3 & 4 — Đủ điều kiện Public Launch & Google Play (Hoàn thành Phase 3 & 4)
- [ ] Chuyển khỏi Render/Neon Free Tier; Docker/Nginx có security headers chuẩn; backup DB được mã hóa và đã test khôi phục thành công (`OPS-1`, `OPS-2`).
- [ ] Sentry, Crashlytics, Prometheus/Grafana và `audit_logs` hoạt động thực tế (`OPS-3`).
- [ ] Load test k6 đạt chuẩn 200–500 CCU không lỗi `5xx`; Leaderboard chống farm điểm (`OPS-4`).
- [ ] Có tối thiểu bộ đề chuẩn bản quyền + biểu điểm V-SAT xác thực (`CONT-1`).
- [ ] Android đổi `applicationId` khỏi `com.example.*`, tách flavor `student`, xuất `.aab`, có Privacy Policy / ToS / Xóa tài khoản trong app (`MOB-1`, `LEG-1`).
