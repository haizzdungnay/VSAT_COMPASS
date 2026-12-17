import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { SUBJECTS } from '../../services/api';
import { VSAT_SPEC, getExpectedVsatDuration } from '../../types/exam';
import {
  AwardIcon,
  CloseIcon,
  CompassLogoIcon,
  MenuIcon
} from '../../components/common/BrandIcons';

const UNIVERSITIES_HIGHLIGHT = [
  { code: 'HUB', name: 'ĐH Ngân hàng TP.HCM' },
  { code: 'UEL', name: 'ĐH Kinh tế - Luật (ĐHQG)' },
  { code: 'CTU', name: 'ĐH Cần Thơ' },
  { code: 'UFM', name: 'ĐH Tài chính - Marketing' },
  { code: 'HCMUS', name: 'ĐH Khoa học Tự nhiên' },
  { code: 'SGU', name: 'ĐH Sài Gòn' }
];

const PLATFORM_FEATURES = [
  {
    icon: 'laptop_mac',
    title: 'Phòng thi CBT chuẩn 2026',
    desc: 'Đồng hồ Web Worker độc lập, tự động lưu bài theo thời gian thực, phím tắt điều hướng nhanh và chống mất dữ liệu khi rớt mạng.'
  },
  {
    icon: 'smartphone',
    title: 'Ứng dụng Android & Luyện thi Offline',
    desc: 'Tải trọn bộ đề thi V-SAT về điện thoại để luyện tập mọi lúc mọi nơi, tự đồng bộ điểm và bài làm khi kết nối lại Internet.'
  },
  {
    icon: 'security',
    title: 'Giám sát Chống gian lận (Proctoring)',
    desc: 'Mô phỏng phòng thi thật với chế độ toàn màn hình, phát hiện chuyển tab và bài nghe tiếng Anh khóa tua (Seek-lock).'
  },
  {
    icon: 'analytics',
    title: 'Giải thích từng bước & Dự đoán ĐH',
    desc: 'Lời giải từng bước hiển thị công thức KaTeX rõ ràng và đối chiếu điểm quy đổi 450 với điểm chuẩn An toàn / Phù hợp / Rủi ro.'
  }
];

export const LandingPage: React.FC = () => {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  return (
    <div className="min-h-screen bg-surface text-on-surface flex flex-col">
      {/* Top Navbar */}
      <header className="sticky top-0 z-40 bg-surface-container-lowest/95 border-b border-outline-variant/40">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between gap-4">
          <Link to="/" className="flex items-center gap-2.5 shrink-0 whitespace-nowrap">
            <div className="w-9 h-9 rounded-xl bg-primary text-on-primary flex items-center justify-center shadow-sm shrink-0">
              <CompassLogoIcon className="w-5 h-5" />
            </div>
            <div className="flex flex-col">
              <span className="font-bold text-[15px] text-primary tracking-tight leading-none whitespace-nowrap">
                V-SAT COMPASS
              </span>
              <span className="text-[10px] text-on-surface-variant font-medium mt-0.5 whitespace-nowrap">
                Ôn luyện &amp; Thi thử V-SAT 2026
              </span>
            </div>
          </Link>

          <nav className="hidden md:flex items-center gap-6 text-sm font-semibold text-on-surface-variant">
            <a href="#cau-truc" className="hover:text-primary transition-colors">
              Cấu trúc V-SAT 2026
            </a>
            <a href="#mon-hoc" className="hover:text-primary transition-colors">
              8 Môn thi
            </a>
            <a href="#tinh-nang" className="hover:text-primary transition-colors">
              Tính năng CBT
            </a>
            <Link to="/pricing" className="hover:text-primary transition-colors">
              Bảng giá
            </Link>
          </nav>

          <div className="hidden md:flex items-center gap-2.5">
            <Link
              to="/login"
              className="px-4 py-2 rounded-xl text-xs font-bold text-primary hover:bg-primary/10 transition-colors"
            >
              Đăng nhập
            </Link>
            <Link
              to="/register"
              className="px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 shadow-sm transition-all"
            >
              Bắt đầu miễn phí
            </Link>
          </div>

          <button
            type="button"
            onClick={() => setMobileMenuOpen((v) => !v)}
            className="md:hidden p-2 rounded-lg text-on-surface hover:bg-surface-container shrink-0"
            aria-label="Mở menu điều hướng"
          >
            {mobileMenuOpen ? <CloseIcon className="w-6 h-6" /> : <MenuIcon className="w-6 h-6" />}
          </button>
        </div>

        {/* Mobile Menu */}
        {mobileMenuOpen && (
          <div className="md:hidden border-t border-outline-variant/20 bg-surface-container-lowest px-4 py-4 space-y-3">
            <div className="flex flex-col gap-2 text-sm font-semibold text-on-surface-variant">
              <a href="#cau-truc" onClick={() => setMobileMenuOpen(false)} className="py-1.5">
                Cấu trúc V-SAT 2026
              </a>
              <a href="#mon-hoc" onClick={() => setMobileMenuOpen(false)} className="py-1.5">
                8 Môn thi chuẩn GDPT 2018
              </a>
              <a href="#tinh-nang" onClick={() => setMobileMenuOpen(false)} className="py-1.5">
                Tính năng Web CBT & Android
              </a>
              <Link to="/pricing" onClick={() => setMobileMenuOpen(false)} className="py-1.5 text-primary">
                Bảng giá gói ôn thi
              </Link>
            </div>
            <div className="grid grid-cols-2 gap-2 pt-2 border-t border-outline-variant/20">
              <Link
                to="/login"
                className="py-2.5 rounded-xl border border-primary/40 text-primary text-xs font-bold text-center"
              >
                Đăng nhập
              </Link>
              <Link
                to="/register"
                className="py-2.5 rounded-xl bg-primary text-on-primary text-xs font-bold text-center"
              >
                Bắt đầu miễn phí
              </Link>
            </div>
          </div>
        )}
      </header>

      {/* Hero Section */}
      <section className="relative bg-primary text-on-primary border-b border-primary-container">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-14 md:py-20 grid grid-cols-1 lg:grid-cols-12 gap-10 items-center">
          <div className="lg:col-span-7 space-y-6">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-primary-container border border-white/20 text-xs font-bold tracking-wide">
              <span className="w-2 h-2 rounded-full bg-emerald-400" aria-hidden="true" />
              <span>CHUẨN CẤU TRÚC KHẢO THÍ V-SAT 2026 · GDPT 2018</span>
            </div>

            <h1 className="text-3xl sm:text-4xl lg:text-5xl font-extrabold tracking-tight leading-tight">
              Chinh phục kỳ thi <span className="text-secondary-fixed whitespace-nowrap">V-SAT 2026</span> với nền tảng luyện thi CBT chuẩn mực
            </h1>

            <p className="text-sm sm:text-base text-on-primary/90 leading-relaxed max-w-2xl">
              Thi thử trực tuyến đúng quy chuẩn 25 câu — <span className="whitespace-nowrap font-semibold">150 điểm thô</span> với đầy đủ 4 dạng thức câu hỏi, chấm điểm lũy tiến tự động, phân tích lời giải chi tiết và dự đoán xác suất trúng tuyển Đại học theo điểm chuẩn thực tế.
            </p>

            <div className="flex flex-col sm:flex-row sm:flex-wrap items-stretch sm:items-center gap-3 pt-2">
              <Link
                to="/register"
                className="w-full sm:w-auto justify-center px-6 py-3 rounded-xl bg-white text-primary font-bold text-sm hover:bg-surface-container-low shadow-sm transition-all flex items-center gap-2 whitespace-nowrap"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">menu_book</span>
                <span>Bắt đầu miễn phí</span>
              </Link>
              <Link
                to="/pricing"
                className="w-full sm:w-auto justify-center px-6 py-3 rounded-xl bg-primary-container hover:bg-primary-container/80 border border-white/30 text-white font-bold text-sm transition-all flex items-center gap-2 whitespace-nowrap"
              >
                <AwardIcon className="w-5 h-5 shrink-0" />
                <span>Xem bảng giá</span>
              </Link>
              <Link
                to="/login"
                className="w-full sm:w-auto text-center px-5 py-2.5 sm:py-3 rounded-xl text-white/90 hover:text-white font-semibold text-sm underline underline-offset-4"
              >
                Đã có tài khoản? Đăng nhập
              </Link>
            </div>
          </div>

          {/* Right Specification Sheet */}
          <div className="lg:col-span-5">
            <div className="rounded-2xl bg-surface-container-lowest text-on-surface border border-outline-variant/40 p-6 space-y-5 shadow-md">
              <div className="flex items-center justify-between gap-2 border-b border-outline-variant/30 pb-3">
                <span className="text-[11px] sm:text-xs font-bold uppercase tracking-wide text-primary whitespace-nowrap">
                  Quy chuẩn đề thi V-SAT 2026
                </span>
                <span className="px-2.5 py-0.5 rounded-full bg-emerald-100 text-emerald-800 text-[11px] font-bold whitespace-nowrap shrink-0 tabular-nums">
                  150 điểm thô
                </span>
              </div>

              <div className="grid grid-cols-2 gap-3">
                {VSAT_SPEC.parts.map((part) => (
                  <div key={part.type} className="p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-1">
                    <div className="text-[11px] text-primary font-bold">Phần {part.roman}</div>
                    <div className="text-sm font-bold text-on-surface">{part.shortLabel}</div>
                    <div className="text-xs text-on-surface-variant font-mono tabular-nums">
                      {part.questionCount} câu · {part.totalPoints}đ
                    </div>
                  </div>
                ))}
              </div>

              <div className="grid grid-cols-3 gap-2 pt-3 border-t border-outline-variant/30 text-center tabular-nums">
                <div>
                  <div className="text-xl font-black text-primary">8</div>
                  <div className="text-[11px] text-on-surface-variant">Môn khảo thí</div>
                </div>
                <div>
                  <div className="text-xl font-black text-primary">90/60p</div>
                  <div className="text-[11px] text-on-surface-variant">Toán, Văn / 6 môn</div>
                </div>
                <div>
                  <div className="text-xl font-black text-primary">25 câu</div>
                  <div className="text-[11px] text-on-surface-variant">6.0 điểm / câu</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* 4 Question Types Showcase */}
      <section id="cau-truc" className="py-16 max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 w-full space-y-8">
        <div className="text-center max-w-3xl mx-auto space-y-2">
          <span className="inline-block px-3 py-1 rounded-full bg-primary/10 text-primary text-xs font-bold">
            CHUẨN HÓA 4 DẠNG THỨC CÂU HỎI
          </span>
          <h2 className="text-2xl sm:text-3xl font-black text-on-surface tracking-tight">
            Bám sát 100% quy chuẩn chấm thi <span className="whitespace-nowrap">V-SAT 2026</span>
          </h2>
          <p className="text-sm text-on-surface-variant">
            Mỗi đề thi gồm đúng {VSAT_SPEC.totalQuestions} câu hỏi ({VSAT_SPEC.pointsPerQuestion.toFixed(1)}đ/câu), tổng điểm tối đa <span className="whitespace-nowrap">{VSAT_SPEC.maxRawScore} điểm thô</span>.
          </p>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
          {VSAT_SPEC.parts.map((part) => (
            <div
              key={part.type}
              className="p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 shadow-sm hover:border-primary/50 hover:shadow-md transition-all flex flex-col justify-between gap-4"
            >
              <div className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="px-2.5 py-1 rounded-lg bg-primary text-on-primary text-xs font-bold">
                    Phần {part.roman}
                  </span>
                  <span className="font-mono text-xs font-bold text-primary">
                    {part.questionCount} câu · {part.totalPoints}đ
                  </span>
                </div>
                <h3 className="font-bold text-base text-on-surface">{part.shortLabel}</h3>
                <p className="text-xs text-on-surface-variant leading-relaxed">{part.scoringRule}</p>
              </div>
              <div className="pt-3 border-t border-outline-variant/20 text-[11px] font-mono text-outline">
                Tối đa {part.pointsPerQuestion.toFixed(1)} điểm / câu
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* 8 Subjects Overview */}
      <section id="mon-hoc" className="py-14 bg-surface-container-low/70 border-y border-outline-variant/20">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 space-y-8">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-3">
            <div className="space-y-1">
              <span className="text-xs font-bold uppercase tracking-wider text-primary">
                CHƯƠNG TRÌNH GDPT 2018
              </span>
              <h2 className="text-2xl font-black text-on-surface">
                Đầy đủ 8 môn thi đánh giá đầu vào Đại học
              </h2>
            </div>
            <p className="text-xs text-on-surface-variant">
              Toán học & Ngữ văn: 90 phút · 6 môn còn lại: 60 phút
            </p>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
            {SUBJECTS.map((sub) => {
              const duration = getExpectedVsatDuration(sub.id, sub.name, sub.code);
              return (
                <div
                  key={sub.id}
                  className="p-4 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 flex items-center justify-between gap-2 shadow-sm"
                >
                  <div>
                    <div className="font-bold text-sm text-on-surface">{sub.name}</div>
                    <div className="text-[11px] font-mono text-outline mt-0.5">
                      {sub.code} · 25 câu
                    </div>
                  </div>
                  <span
                    className={`px-2.5 py-1 rounded-full text-[11px] font-bold ${
                      duration === 90
                        ? 'bg-primary/10 text-primary'
                        : 'bg-secondary-fixed text-on-secondary-fixed-variant'
                    }`}
                  >
                    {duration}p
                  </span>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Platform Features & Admission Predictor Highlight */}
      <section id="tinh-nang" className="py-16 max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 w-full space-y-12">
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
          {PLATFORM_FEATURES.map((feat) => (
            <div
              key={feat.title}
              className="p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 space-y-3 shadow-sm"
            >
              <div className="w-11 h-11 rounded-xl bg-primary/10 text-primary flex items-center justify-center">
                <span className="material-symbols-outlined text-[24px]" aria-hidden="true">{feat.icon}</span>
              </div>
              <h3 className="font-bold text-base text-on-surface">{feat.title}</h3>
              <p className="text-xs text-on-surface-variant leading-relaxed">{feat.desc}</p>
            </div>
          ))}
        </div>

        {/* Admission Highlight Box */}
        <div className="rounded-2xl bg-surface-container-low border border-primary/25 p-6 sm:p-8 flex flex-col lg:flex-row items-start lg:items-center justify-between gap-6">
          <div className="space-y-2 max-w-2xl">
            <div className="inline-flex items-center gap-1.5 text-xs font-bold text-primary">
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">school</span>
              <span>ĐỐI CHIẾU ĐIỂM CHUẨN ĐẠI HỌC</span>
            </div>
            <h3 className="text-xl sm:text-2xl font-black text-on-surface">
              Dự đoán xác suất trúng tuyển Đại học ngay sau khi nộp bài
            </h3>
            <p className="text-xs sm:text-sm text-on-surface-variant leading-relaxed">
              Tự động quy đổi tổng điểm tổ hợp 3 môn (thang 450) và phân loại ngành học theo 3 nhóm An toàn (SAFE), Phù hợp (FIT) và Rủi ro (RISK).
            </p>
            <div className="flex flex-wrap gap-2 pt-2">
              {UNIVERSITIES_HIGHLIGHT.map((u) => (
                <span
                  key={u.code}
                  className="px-2.5 py-1 rounded-full bg-surface-container-lowest border border-outline-variant/40 text-[11px] font-semibold text-on-surface"
                >
                  <strong className="text-primary font-mono">{u.code}</strong> · {u.name}
                </span>
              ))}
            </div>
          </div>

          <div className="flex flex-col sm:flex-row lg:flex-col gap-2.5 w-full lg:w-auto flex-shrink-0">
            <Link
              to="/register"
              className="px-6 py-3 rounded-xl bg-primary text-on-primary text-xs font-bold text-center hover:bg-primary/90 shadow-sm"
            >
              Tạo tài khoản thi thử ngay
            </Link>
            <Link
              to="/pricing"
              className="px-6 py-3 rounded-xl bg-surface-container-lowest border border-primary/30 text-primary text-xs font-bold text-center hover:bg-primary/5"
            >
              Khám phá gói ôn luyện VIP
            </Link>
          </div>
        </div>
      </section>

      {/* Footer */}
      <footer className="mt-auto border-t border-outline-variant/30 bg-surface-container-lowest">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-on-surface-variant">
          <div className="flex items-center gap-2 font-semibold text-on-surface">
            <CompassLogoIcon className="w-4 h-4 text-primary shrink-0" />
            <span>© 2026 V-SAT Compass. Nền tảng ôn luyện &amp; thi thử V-SAT chuẩn hóa.</span>
          </div>
          <div className="flex flex-wrap items-center gap-4 font-semibold">
            <Link to="/pricing" className="hover:text-primary transition-colors">Bảng giá</Link>
            <Link to="/privacy" className="hover:text-primary transition-colors">Chính sách bảo mật</Link>
            <Link to="/terms" className="hover:text-primary transition-colors">Điều khoản sử dụng</Link>
            <Link to="/login" className="hover:text-primary transition-colors">Đăng nhập</Link>
            <Link to="/register" className="hover:text-primary transition-colors">Đăng ký</Link>
          </div>
        </div>
      </footer>
    </div>
  );
};
