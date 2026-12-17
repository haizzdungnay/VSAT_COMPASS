import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import type { PublicExamSummary, PublicExamWindow, StudentSessionInfo, StudentExamMode } from '../../types/student-cbt';
import { formatDifficultyVi, VSAT_SPEC } from '../../types/exam';
import { fetchPublicExams, fetchPublicExamWindows, getStoredUser, startStudentSession } from '../../services/api';
import { formatVnd } from '../../utils/cbt';
import { AdmissionPredictorWidget } from './AdmissionPredictorWidget';
import { VietQrCheckoutModal, type VietQrCheckoutTarget } from './VietQrCheckoutModal';
import { useFeedback } from '../../components/common/useFeedback';

interface StudentExamLobbyProps {
  onStartExam: (sessionInfo: StudentSessionInfo, examTitle: string, durationMinutes: number) => void;
}

const SUBJECT_FILTERS = [
  'Tất cả',
  'Toán học',
  'Ngữ văn',
  'Vật lí',
  'Hóa học',
  'Sinh học',
  'Tiếng Anh',
  'Lịch sử',
  'Địa lí'
];

export const StudentExamLobby: React.FC<StudentExamLobbyProps> = ({ onStartExam }) => {
  const navigate = useNavigate();
  const { toast } = useFeedback();
  const currentUser = getStoredUser();

  const [exams, setExams] = useState<PublicExamSummary[]>([]);
  const [windows, setWindows] = useState<PublicExamWindow[]>([]);
  const [selectedSubject, setSelectedSubject] = useState<string>('Tất cả');
  const [loading, setLoading] = useState<boolean>(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [startingId, setStartingId] = useState<number | null>(null);
  const [isProctoringEnabled, setIsProctoringEnabled] = useState<boolean>(false);
  const [startError, setStartError] = useState<string | null>(null);
  const [checkoutTarget, setCheckoutTarget] = useState<VietQrCheckoutTarget | null>(null);

  const loadLobbyData = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const [examsRes, windowsRes] = await Promise.all([
        fetchPublicExams(0, 50),
        fetchPublicExamWindows()
      ]);
      setExams(examsRes.content || []);
      setWindows(windowsRes || []);
    } catch (err: unknown) {
      setLoadError(err instanceof Error ? err.message : 'Không thể tải danh sách đề thi và ca thi.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let isMounted = true;
    Promise.all([fetchPublicExams(0, 50), fetchPublicExamWindows()])
      .then(([examsRes, windowsRes]) => {
        if (!isMounted) return;
        setExams(examsRes.content || []);
        setWindows(windowsRes || []);
        setLoadError(null);
      })
      .catch((err: unknown) => {
        if (!isMounted) return;
        setLoadError(err instanceof Error ? err.message : 'Không thể tải danh sách đề thi và ca thi.');
      })
      .finally(() => {
        if (isMounted) setLoading(false);
      });
    return () => {
      isMounted = false;
    };
  }, []);

  const handleStartExam = async (exam: PublicExamSummary, mode: StudentExamMode = 'MOCK_EXAM', examWindowId?: number) => {
    try {
      setStartError(null);
      setStartingId(exam.id);
      const effectiveMode: StudentExamMode = (mode === 'MOCK_EXAM' && isProctoringEnabled) ? 'SCHEDULED_MOCK' : mode;
      const session = await startStudentSession({
        examId: exam.id,
        mode: effectiveMode,
        totalQuestions: exam.questionCount,
        examWindowId
      });
      onStartExam(session, exam.title, exam.durationMinutes);
    } catch (err: unknown) {
      console.warn('Start session error:', err);
      setStartError(err instanceof Error ? err.message : 'Không thể bắt đầu phiên thi. Vui lòng thử lại.');
    } finally {
      setStartingId(null);
    }
  };

  const handleUnlockExam = (exam: PublicExamSummary) => {
    if (exam.pricingType === 'PACKAGE' && (!exam.price || exam.price <= 0)) {
      navigate('/student/pricing');
      return;
    }
    if (currentUser?.role && currentUser.role.toUpperCase() !== 'STUDENT') {
      toast('info', 'Tài khoản quản trị không thể tự tạo đơn VietQR. Vui lòng dùng tài khoản Thí sinh hoặc cấp quyền ở mục Đơn hàng.');
      return;
    }
    setCheckoutTarget({
      type: 'EXAM',
      examId: exam.id,
      title: exam.title,
      price: exam.price
    });
  };

  const filteredExams = exams.filter(e => {
    if (!e.questionCount || e.questionCount <= 0) return false;
    if (selectedSubject === 'Tất cả') return true;
    return e.subjectName.toLowerCase().includes(selectedSubject.toLowerCase());
  });

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      {/* Header Banner */}
      <div className="rounded-2xl bg-primary border border-primary-container p-6 text-on-primary shadow-sm">
        <div className="max-w-3xl space-y-2">
          <div className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-primary-container border border-white/20 text-xs font-semibold tracking-wide">
            <span className="w-2 h-2 rounded-full bg-emerald-400" aria-hidden="true" />
            HỆ THỐNG THI TRỰC TUYẾN COMPUTER-BASED TESTING (CBT)
          </div>
          <h1 className="font-headline-lg font-bold text-2xl md:text-3xl">
            Cổng Thi &amp; Khảo Sát Năng Lực V-SAT 2026
          </h1>
          <p className="text-on-primary/90 text-sm md:text-base leading-relaxed">
            Môi trường thi chuẩn hóa theo quy định tuyển sinh đại học của Bộ Giáo dục &amp; Đào tạo. Đồng hồ Web Worker độc lập, tự động lưu câu trả lời mỗi 15 giây và chấm điểm phân hóa 4 phần chuẩn V-SAT 2026.
          </p>
        </div>
      </div>

      {/* V-SAT Standard Structure Overview (Single Source of Truth) */}
      <div className="space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <div className="text-xs font-bold uppercase tracking-wider text-primary flex items-center gap-1.5">
            <span className="material-symbols-outlined text-[18px]">verified</span>
            <span>Cấu trúc đề thi chuẩn V-SAT 2026 (4 phần — {VSAT_SPEC.totalQuestions} câu — {VSAT_SPEC.maxRawScore} điểm thô)</span>
          </div>
          <span className="text-xs text-outline font-medium">
            Thời gian làm bài chuẩn: Toán học &amp; Ngữ văn 90 phút; Vật lí, Hóa học, Sinh học, Lịch sử, Địa lí, Tiếng Anh 60 phút
          </span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {VSAT_SPEC.parts.map((part) => {
            const icon =
              part.type === 'TRUE_FALSE'
                ? 'check_circle'
                : part.type === 'SINGLE_CHOICE'
                ? 'format_list_bulleted'
                : part.type === 'MATCHING'
                ? 'sync_alt'
                : 'edit_note';
            return (
              <div
                key={part.type}
                className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/30 space-y-2 shadow-sm flex flex-col justify-between"
              >
                <div className="space-y-2">
                  <div className="flex items-center gap-2 text-primary font-bold text-sm">
                    <span className="material-symbols-outlined text-[20px]">{icon}</span>
                    <span>Phần {part.roman}: {part.shortLabel}</span>
                  </div>
                  <p className="text-xs text-on-surface-variant leading-relaxed">
                    {part.questionCount} câu ({part.pointsPerQuestion.toFixed(1)}đ/câu). {part.scoringRule}
                  </p>
                </div>
                <div className="text-[11px] font-semibold text-primary pt-2 border-t border-outline-variant/20">
                  {part.questionCount} câu • Tối đa {part.totalPoints} điểm
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* P4: Proctoring Mode Setting Bar */}
      <div className={`p-4 rounded-xl border transition-all flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
        isProctoringEnabled
          ? 'bg-rose-50/80 border-rose-300 text-rose-950 shadow-sm'
          : 'bg-surface-container-lowest border-outline-variant/30 text-on-surface'
      }`}>
        <div className="flex items-center gap-3">
          <div className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 ${
            isProctoringEnabled ? 'bg-rose-600 text-white' : 'bg-surface-container-high text-outline'
          }`}>
            <span className="material-symbols-outlined text-[22px]">
              {isProctoringEnabled ? 'security' : 'shield'}
            </span>
          </div>
          <div className="space-y-0.5">
            <div className="flex items-center gap-2 flex-wrap">
              <span className="font-bold text-sm">Chế độ Giám sát Thi Chống Gian lận (Proctoring Mode)</span>
              {isProctoringEnabled && (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-rose-200 text-rose-800">
                  ĐANG BẬT
                </span>
              )}
            </div>
            <p className="text-xs text-on-surface-variant">
              Bắt buộc toàn màn hình, ghi nhận vi phạm khi chuyển tab hoặc mất tiêu điểm, tự động nộp bài khi vi phạm 3 lần.
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => setIsProctoringEnabled(prev => !prev)}
          className={`px-4 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-2 flex-shrink-0 ${
            isProctoringEnabled
              ? 'bg-rose-600 text-white hover:bg-rose-700 shadow-sm'
              : 'bg-surface-container-high text-on-surface hover:bg-surface-container-highest border border-outline-variant/40'
          }`}
        >
          <span className="material-symbols-outlined text-[18px]">
            {isProctoringEnabled ? 'check_circle' : 'toggle_off'}
          </span>
          <span>{isProctoringEnabled ? 'Giám sát: BẬT' : 'Bật chế độ Giám sát'}</span>
        </button>
      </div>

      {loadError && (
        <div
          role="alert"
          className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 flex items-center justify-between gap-3 text-sm"
        >
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[20px] text-rose-600">cloud_off</span>
            <span className="font-medium">{loadError}</span>
          </div>
          <button
            type="button"
            onClick={loadLobbyData}
            className="px-3 py-1.5 rounded-lg bg-rose-600 text-white text-xs font-bold hover:bg-rose-700 transition-colors"
          >
            Thử lại
          </button>
        </div>
      )}

      {startError && (
        <div
          role="alert"
          className="p-3.5 rounded-xl bg-error-container/30 border border-error/40 text-error flex items-center justify-between gap-3 text-sm"
        >
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[20px]">error</span>
            <span className="font-medium">{startError}</span>
          </div>
          <button
            type="button"
            onClick={() => setStartError(null)}
            className="text-xs font-semibold underline hover:no-underline"
          >
            Đóng
          </button>
        </div>
      )}

      {/* Ca thi sắp & đang diễn ra */}
      {windows.length > 0 && (
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-headline-sm font-bold text-lg text-on-surface flex items-center gap-2">
              <span className="material-symbols-outlined text-primary text-[22px]">timer</span>
              Ca thi trực tuyến sắp &amp; đang diễn ra
            </h2>
            <span className="text-xs text-on-surface-variant font-medium">
              {windows.length} ca thi đang mở
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            {windows.map(win => (
              <div
                key={win.id}
                className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/40 hover:border-primary/50 transition-all space-y-3 flex flex-col justify-between"
              >
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-mono px-2 py-0.5 rounded bg-surface-container-high text-on-surface font-semibold">
                      {win.windowCode}
                    </span>
                    <span
                      className={`text-[10px] font-bold px-2 py-0.5 rounded-full flex items-center gap-1 ${
                        win.status === 'RUNNING'
                          ? 'bg-emerald-100 text-emerald-800'
                          : 'bg-amber-100 text-amber-800'
                      }`}
                    >
                      <span className={`w-1.5 h-1.5 rounded-full ${win.status === 'RUNNING' ? 'bg-emerald-600' : 'bg-amber-600'}`} />
                      {win.status === 'RUNNING' ? 'Đang diễn ra' : 'Sắp diễn ra'}
                    </span>
                  </div>
                  <h3 className="font-headline-sm font-semibold text-sm text-on-surface line-clamp-2">
                    {win.name}
                  </h3>
                  <div className="text-xs text-on-surface-variant flex items-center gap-2">
                    <span>Môn: {win.subjectName || 'V-SAT'}</span>
                    <span>•</span>
                    <span>{win.activeCandidates ?? 0} thí sinh</span>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => {
                    const matchedExam = exams.find(e => e.id === win.examId) || {
                      id: win.examId,
                      examCode: win.examCode,
                      title: win.examTitle,
                      subjectId: 1,
                      subjectName: win.subjectName || 'Toán học',
                      questionCount: 25,
                      durationMinutes: 90,
                      difficulty: 'HARD' as const
                    };
                    void handleStartExam(matchedExam, win.mode, win.id);
                  }}
                  disabled={startingId !== null}
                  className="w-full py-2 px-3 rounded-lg bg-primary text-on-primary font-label-md text-xs font-semibold hover:bg-primary/90 transition-colors flex items-center justify-center gap-1.5 shadow-sm disabled:opacity-50"
                >
                  <span className="material-symbols-outlined text-[16px]">play_circle</span>
                  <span>Vào thi ca này</span>
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Danh sách Đề thi công khai */}
      <div className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-outline-variant/30 pb-3">
          <div>
            <h2 className="font-headline-sm font-bold text-lg text-on-surface flex items-center gap-2">
              <span className="material-symbols-outlined text-primary text-[22px]">assignment</span>
              Danh sách đề thi V-SAT công khai
            </h2>
            <p className="text-xs text-on-surface-variant">
              Chọn đề thi để luyện tập hoặc kiểm tra năng lực độc lập với bảng bấm giờ CBT
            </p>
          </div>

          {/* Subject Filter Pills */}
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1 max-w-full">
            {SUBJECT_FILTERS.map(sub => (
              <button
                key={sub}
                type="button"
                onClick={() => setSelectedSubject(sub)}
                className={`px-3 py-1 rounded-full text-xs font-semibold whitespace-nowrap transition-colors ${
                  selectedSubject === sub
                    ? 'bg-primary text-on-primary shadow-sm'
                    : 'bg-surface-container-high text-on-surface-variant hover:bg-surface-container-highest'
                }`}
              >
                {sub}
              </button>
            ))}
          </div>
        </div>

        {loading ? (
          <div className="p-12 text-center text-on-surface-variant space-y-2">
            <span className="material-symbols-outlined text-3xl animate-spin text-primary">sync</span>
            <p className="text-sm">Đang tải danh sách đề thi V-SAT...</p>
          </div>
        ) : filteredExams.length === 0 ? (
          <div className="p-12 rounded-xl bg-surface-container-lowest border border-outline-variant/30 text-center text-on-surface-variant">
            <span className="material-symbols-outlined text-4xl text-outline mb-2">find_in_page</span>
            <p className="text-sm">Không tìm thấy đề thi phù hợp với bộ lọc môn học.</p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
            {filteredExams.map(exam => {
              const isFree = !exam.pricingType || exam.pricingType === 'FREE';
              const isLocked = !isFree && exam.hasAccess === false;

              return (
                <div
                  key={exam.id}
                  className="p-5 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 hover:border-primary/50 hover:shadow-md transition-all flex flex-col justify-between space-y-4"
                >
                  <div className="space-y-2.5">
                    <div className="flex items-center justify-between gap-2 flex-wrap">
                      <span className="text-[11px] font-bold px-2.5 py-0.5 rounded-full bg-primary-container text-on-primary">
                        {exam.subjectName}
                      </span>

                      <div className="flex items-center gap-1.5">
                        {isFree ? (
                          <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
                            Miễn phí
                          </span>
                        ) : exam.hasAccess ? (
                          <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 flex items-center gap-0.5">
                            <span className="material-symbols-outlined text-[12px]">lock_open</span>
                            Đã mở khóa
                          </span>
                        ) : (
                          <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-amber-100 text-amber-900 flex items-center gap-0.5">
                            <span className="material-symbols-outlined text-[12px]">lock</span>
                            {exam.pricingType === 'PACKAGE' && (!exam.price || exam.price <= 0)
                              ? 'Theo gói VIP'
                              : formatVnd(exam.price)}
                          </span>
                        )}
                        <span className="text-[11px] font-mono text-outline">
                          {exam.examCode}
                        </span>
                      </div>
                    </div>

                    <h3 className="font-headline-sm font-bold text-base text-on-surface line-clamp-2">
                      {exam.title}
                    </h3>

                    <p className="text-xs text-on-surface-variant line-clamp-2">
                      {exam.description || 'Đề thi khảo sát năng lực V-SAT bám sát cấu trúc 4 phần với câu hỏi thực tế và bài toán liên môn.'}
                    </p>

                    {/* Badges metadata */}
                    <div className="grid grid-cols-3 gap-2 pt-1 border-t border-outline-variant/20 text-center tabular-nums">
                      <div className="p-1.5 rounded bg-surface-container-low">
                        <div className="text-[10px] text-outline">Thời gian</div>
                        <div className="font-bold text-xs text-on-surface">{exam.durationMinutes} phút</div>
                      </div>
                      <div className="p-1.5 rounded bg-surface-container-low">
                        <div className="text-[10px] text-outline">Số câu</div>
                        <div className="font-bold text-xs text-on-surface">{exam.questionCount} câu</div>
                      </div>
                      <div className="p-1.5 rounded bg-surface-container-low">
                        <div className="text-[10px] text-outline">Độ khó</div>
                        <div className="font-bold text-xs text-amber-700">{formatDifficultyVi(exam.difficulty)}</div>
                      </div>
                    </div>
                  </div>

                  {isLocked ? (
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => handleUnlockExam(exam)}
                        className="flex-1 py-2.5 px-4 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-label-md text-xs font-bold transition-all flex items-center justify-center gap-1.5 shadow-sm"
                      >
                        <span className="material-symbols-outlined text-[18px]">qr_code_2</span>
                        <span>
                          {exam.pricingType === 'PACKAGE' && (!exam.price || exam.price <= 0)
                            ? 'Xem gói mở khóa'
                            : `Mở khóa ngay (${formatVnd(exam.price)})`}
                        </span>
                      </button>
                      <button
                        type="button"
                        onClick={() => navigate('/student/pricing')}
                        className="px-3 py-2.5 rounded-xl border border-outline-variant/50 text-on-surface-variant hover:bg-surface-container text-xs font-bold"
                        title="Xem các gói ôn thi ưu đãi"
                      >
                        Gói VIP
                      </button>
                    </div>
                  ) : (
                    <button
                      type="button"
                      onClick={() => void handleStartExam(exam, 'MOCK_EXAM')}
                      disabled={startingId !== null}
                      className="w-full py-2.5 px-4 rounded-xl bg-primary text-on-primary font-label-md text-sm font-bold hover:bg-primary/90 transition-all flex items-center justify-center gap-2 shadow-sm disabled:opacity-50"
                    >
                      {startingId === exam.id ? (
                        <>
                          <span className="material-symbols-outlined text-[18px] animate-spin">sync</span>
                          <span>Đang chuẩn bị đề thi...</span>
                        </>
                      ) : (
                        <>
                          <span className="material-symbols-outlined text-[18px]">play_circle</span>
                          <span>Bắt đầu làm bài (CBT)</span>
                        </>
                      )}
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* P2: Admission Predictor Section */}
      <AdmissionPredictorWidget
        initialScore={320}
        title="Dự đoán Trúng tuyển Đại học theo Điểm V-SAT (Admission Engine)"
        subtitle="Học sinh có thể thử nhập điểm V-SAT ước tính để kiểm tra cơ hội trúng tuyển vào các trường ĐH Ngân hàng (HUB), Kinh tế - Luật (UEL), Cần Thơ (CTU), Tài chính - Marketing (UFM), KHTN (HCMUS), Sài Gòn (SGU)."
      />

      {/* VietQR Checkout Modal */}
      <VietQrCheckoutModal
        isOpen={Boolean(checkoutTarget)}
        target={checkoutTarget}
        onClose={() => setCheckoutTarget(null)}
        onPaymentSuccess={() => {
          void loadLobbyData();
        }}
      />
    </div>
  );
};
