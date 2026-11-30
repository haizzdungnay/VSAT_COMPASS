# V-SAT Compass — Media Assets

Thư mục lưu toàn bộ ảnh và GIF minh họa cho `README.md` và `README.en.md`.

## Cấu trúc

- `brand/` — Banner hero (`banner.webp`, `banner-en.webp`, 1280×360)
- `web/` — Ảnh chụp Web Admin (1280px WebP, nguồn 1440×900)
- `cbt/` — Ảnh chụp Web Student CBT (1280px WebP, nguồn 1440×900)
- `android/` — Ảnh chụp Android Native `v0.5.0` (480px WebP, demo status bar)
- `gif/` — GIF quy trình (`exam-wizard.gif`, `cbt-exam.gif`, `android-exam.gif`)

## Ghi chú

- Video demo MP4 (~1.3 MB, H.264 720p) không commit vào repo để tránh phình Git history; upload qua GitHub `user-attachments` và gắn URL trực tiếp trong README.
- Nén lại ảnh bằng `ffmpeg`: `ffmpeg -i in.png -vf "scale=1280:-1:flags=lanczos" -c:v libwebp -quality 84 out.webp`.
