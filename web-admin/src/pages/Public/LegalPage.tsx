import React from 'react';
import { Link } from 'react-router-dom';
import { CompassLogoIcon } from '../../components/common/BrandIcons';

interface LegalPageProps {
  type: 'privacy' | 'terms';
  embedded?: boolean;
}

export const LegalPage: React.FC<LegalPageProps> = ({ type, embedded = false }) => {
  const isPrivacy = type === 'privacy';

  return (
    <div className={embedded ? 'w-full' : 'min-h-screen bg-surface flex flex-col'}>
      {!embedded && (
        <header className="sticky top-0 z-40 bg-surface-container-lowest border-b border-outline-variant/30">
          <div className="max-w-5xl mx-auto px-3 sm:px-6 h-16 flex items-center justify-between gap-2">
            <Link to="/" className="flex items-center gap-2 shrink-0 whitespace-nowrap">
              <div className="w-8 h-8 sm:w-9 sm:h-9 rounded-xl bg-primary text-on-primary flex items-center justify-center shadow-sm shrink-0">
                <CompassLogoIcon className="w-5 h-5" />
              </div>
              <span className="font-bold text-sm sm:text-[15px] text-primary tracking-tight whitespace-nowrap shrink-0">
                V-SAT COMPASS
              </span>
            </Link>
            <div className="flex items-center gap-2 sm:gap-3 text-xs font-bold shrink-0">
              <Link
                to={isPrivacy ? '/terms' : '/privacy'}
                className="hidden sm:inline-flex text-on-surface-variant hover:text-primary whitespace-nowrap"
              >
                {isPrivacy ? 'Điều khoản sử dụng' : 'Chính sách bảo mật'}
              </Link>
              <Link
                to="/login"
                className="px-3.5 sm:px-4 py-2 rounded-xl bg-primary text-on-primary hover:bg-primary/90 whitespace-nowrap shrink-0"
              >
                Đăng nhập
              </Link>
            </div>
          </div>
        </header>
      )}

      <main className={embedded ? 'max-w-4xl mx-auto px-4 sm:px-6 py-6 sm:py-8 w-full' : 'max-w-4xl mx-auto px-4 sm:px-6 py-10 flex-1 w-full'}>
        {embedded && (
          <div className="mb-4 flex items-center justify-end gap-3 text-xs font-semibold">
            <Link
              to={isPrivacy ? '/terms' : '/privacy'}
              className="text-primary hover:underline whitespace-nowrap"
            >
              {isPrivacy ? 'Xem Điều khoản sử dụng →' : 'Xem Chính sách bảo mật →'}
            </Link>
          </div>
        )}
        <article className="bg-surface-container-lowest rounded-3xl border border-outline-variant/30 shadow-sm p-6 sm:p-10 space-y-6">
          <div className="border-b border-outline-variant/20 pb-5 space-y-2">
            <span className="inline-block px-3 py-1 rounded-full bg-primary/10 text-primary text-[11px] font-bold uppercase tracking-wider">
              {isPrivacy ? 'Nghị định 13/2023/NĐ-CP' : 'Quy định sử dụng dịch vụ'}
            </span>
            <h1 className="text-2xl sm:text-3xl font-black text-on-surface tracking-tight">
              {isPrivacy ? 'Chính sách Bảo mật Dữ liệu Cá nhân' : 'Điều khoản Sử dụng Dịch vụ V-SAT Compass'}
            </h1>
            <p className="text-xs text-outline">
              Cập nhật lần cuối: 01/01/2026 · Áp dụng cho Web Portal & Ứng dụng di động V-SAT Compass
            </p>
          </div>

          {isPrivacy ? (
            <div className="space-y-6 text-sm text-on-surface-variant leading-relaxed">
              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">1. Phạm vi thu thập dữ liệu cá nhân</h2>
                <p>
                  Tuân thủ Nghị định số 13/2023/NĐ-CP ngày 17/04/2023 của Chính phủ về bảo vệ dữ liệu cá nhân, V-SAT Compass chỉ thu thập các thông tin cần thiết để cung cấp dịch vụ luyện thi và đánh giá năng lực:
                </p>
                <ul className="list-disc list-inside space-y-1 pl-2">
                  <li>Thông tin định danh cơ bản: Họ và tên, địa chỉ email, số điện thoại (tùy chọn), ảnh đại diện.</li>
                  <li>Dữ liệu học tập: Lịch sử làm bài thi CBT, câu trả lời, thời gian làm bài, điểm số và nhật ký giám sát phòng thi (Proctoring) khi bật chế độ thi thử theo ca.</li>
                  <li>Dữ liệu giao dịch: Mã đơn hàng VietQR, lịch sử mở khóa đề thi và gói ôn luyện (chúng tôi không lưu trữ mật khẩu ngân hàng hay số thẻ tín dụng).</li>
                </ul>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">2. Mục đích xử lý và bảo mật dữ liệu</h2>
                <p>
                  Dữ liệu của bạn được mã hóa trong quá trình truyền tải (HTTPS/TLS) và lưu trữ an toàn nhằm: xác thực tài khoản, chấm điểm bài thi chuẩn V-SAT 2026, đồng bộ bài thi giữa Web và Android Offline, cá nhân hóa gợi ý trường Đại học, và xử lý đối soát thanh toán VietQR. Chúng tôi cam kết không bán hoặc chia sẻ dữ liệu cá nhân cho bên thứ ba ngoài phạm vi pháp luật yêu cầu.
                </p>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">3. Quyền của chủ thể dữ liệu & Quyền tự xóa tài khoản</h2>
                <p>
                  Theo Điều 9 Nghị định 13/2023/NĐ-CP, người dùng có toàn quyền xem, chỉnh sửa hồ sơ cá nhân, rút lại sự đồng ý tham gia Bảng xếp hạng công khai và <strong>yêu cầu xóa, ẩn danh hóa tài khoản vĩnh viễn</strong> trực tiếp trong mục <em>Tài khoản → Vùng nguy hiểm — Xóa tài khoản</em> bất cứ lúc nào.
                </p>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">4. Thời gian lưu trữ và liên hệ bảo vệ dữ liệu</h2>
                <p>
                  Dữ liệu cá nhân được lưu trữ trong suốt thời gian tài khoản hoạt động hoặc cho tới khi người dùng yêu cầu xóa. Các bản ghi hóa đơn/giao dịch được lưu giữ tối thiểu theo quy định kế toán hiện hành. Mọi yêu cầu về bảo mật dữ liệu vui lòng gửi tới email: <span className="font-semibold text-primary">privacy@vsatcompass.vn</span>.
                </p>
              </section>
            </div>
          ) : (
            <div className="space-y-6 text-sm text-on-surface-variant leading-relaxed">
              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">1. Chấp nhận điều khoản & Tài khoản người dùng</h2>
                <p>
                  Khi đăng ký và sử dụng V-SAT Compass, bạn cam kết cung cấp thông tin chính xác, tự bảo mật mật khẩu đăng nhập và không chia sẻ tài khoản cho nhiều người cùng sử dụng trái phép. Người dùng dưới 16 tuổi cần có sự đồng ý của phụ huynh hoặc người giám hộ khi thực hiện giao dịch trả phí.
                </p>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">2. Quy chế phòng thi trực tuyến (CBT) & Bản quyền nội dung</h2>
                <p>
                  Toàn bộ ngân hàng câu hỏi, ma trận đề thi, tệp âm thanh bài nghe Tiếng Anh và lời giải trên V-SAT Compass thuộc quyền sở hữu trí tuệ của V-SAT Compass. Nghiêm cấm hành vi sao chép hàng loạt, quay chụp phát tán đề thi hoặc can thiệp kỹ thuật vào cơ chế chấm thi và chống gian lận (Proctoring).
                </p>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">3. Chính sách Thanh toán VietQR, Hủy đơn & Hoàn tiền</h2>
                <ul className="list-disc list-inside space-y-1 pl-2">
                  <li>Đơn hàng VietQR có hiệu lực trong vòng 15 phút. Bạn có thể chủ động hủy đơn hàng chưa thanh toán bất cứ lúc nào.</li>
                  <li>Quyền truy cập đề thi/gói ôn luyện được kích hoạt tự động ngay sau khi ngân hàng xác nhận chuyển khoản đúng nội dung.</li>
                  <li>Chính sách hoàn tiền: Hỗ trợ hoàn 100% trong vòng 07 ngày nếu phát sinh lỗi kỹ thuật từ hệ thống hoặc chuyển khoản trùng lặp, với điều kiện gói đề chưa được sử dụng vượt quá 1 lượt thi thử. Trường hợp chuyển khoản sai nội dung sẽ được Quản trị viên đối soát thủ công trong 24 giờ làm việc.</li>
                </ul>
              </section>

              <section className="space-y-2">
                <h2 className="text-base font-bold text-on-surface">4. Giới hạn trách nhiệm & Hỗ trợ</h2>
                <p>
                  Kết quả dự đoán trúng tuyển Đại học dựa trên dữ liệu điểm chuẩn tham khảo các năm trước và chỉ mang tính chất định hướng. Mọi thắc mắc về học thuật hoặc thanh toán vui lòng gửi Ticket trực tiếp trong ứng dụng hoặc liên hệ <span className="font-semibold text-primary">support@vsatcompass.vn</span>.
                </p>
              </section>
            </div>
          )}
        </article>
      </main>

      {!embedded && (
        <footer className="border-t border-outline-variant/30 bg-surface-container-lowest py-6">
          <div className="max-w-5xl mx-auto px-4 sm:px-6 flex flex-wrap items-center justify-between gap-3 text-xs text-on-surface-variant">
            <span>© 2026 V-SAT Compass</span>
            <div className="flex items-center gap-4 font-semibold">
              <Link to="/" className="hover:text-primary">Trang chủ</Link>
              <Link to="/pricing" className="hover:text-primary">Bảng giá</Link>
              <Link to="/privacy" className="hover:text-primary">Bảo mật</Link>
              <Link to="/terms" className="hover:text-primary">Điều khoản</Link>
            </div>
          </div>
        </footer>
      )}
    </div>
  );
};
