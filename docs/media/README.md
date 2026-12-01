# V-SAT Compass — Media Assets

Thư mục lưu toàn bộ ảnh và GIF minh họa cho `README.md` và `README.en.md`.

## Cấu trúc

- `brand/` — Banner 1280×400 dùng chung cho hai bản README (`banner.webp`). `banner-en.webp` lưu banner tiếng Anh của bố cục cũ.
- `web/` — Ảnh chụp Web Admin (1280px WebP, nguồn 1440×900)
- `cbt/` — Ảnh chụp Web Student CBT (1280px WebP, nguồn 1440×900)
- `android/` — Ảnh chụp Android Native `v0.5.0` (480px WebP, demo status bar)
- `gif/` — GIF quy trình (`exam-wizard.gif`, `cbt-exam.gif`, `android-exam.gif`)

## Ghi chú

- Demo trong README dùng GIF trong thư mục `gif/` để hiển thị trực tiếp trên GitHub.
- Nén lại ảnh bằng `ffmpeg`: `ffmpeg -i in.png -vf "scale=1280:-1:flags=lanczos" -c:v libwebp -quality 84 out.webp`.
