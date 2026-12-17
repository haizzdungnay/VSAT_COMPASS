import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import type {
  PublicExamSummary,
  PublicExamWindow,
  StudentExamMode,
  StudentSessionInfo
} from '../../types/student-cbt';
import {
  SUBJECTS,
  fetchPublicExamWindows,
  fetchPublicExams,
  getStoredUser,
  startStudentSession
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { useFeedback } from '../../components/common/useFeedback';
import { AdmissionPredictorWidget } from './AdmissionPredictorWidget';
import { VietQrCheckoutModal, type VietQrCheckoutTarget } from './VietQrCheckoutModal';
import { VsatSpecOverviewGrid } from './components/VsatSpecOverviewGrid';
import { ProctoringModeBar } from './components/ProctoringModeBar';
import { ActiveWindowsGrid } from './components/ActiveWindowsGrid';
import { PublicExamCard } from './components/PublicExamCard';

interface StudentExamLobbyProps {
  onStartExam: (sessionInfo: StudentSessionInfo, examTitle: string, durationMinutes: number) => void;
}

interface LobbyData {
  exams: PublicExamSummary[];
  windows: PublicExamWindow[];
}

const INITIAL_LOBBY_DATA: LobbyData = {
  exams: [],
  windows: []
};

const SUBJECT_FILTERS: readonly string[] = ['Tất cả', ...SUBJECTS.map((sub) => sub.name)];

export const StudentExamLobby: React.FC<StudentExamLobbyProps> = ({ onStartExam }) => {
  const navigate = useNavigate();
  const { toast } = useFeedback();
  const currentUser = getStoredUser();

  const [selectedSubject, setSelectedSubject] = useState<string>('Tất cả');
  const [startingId, setStartingId] = useState<number | null>(null);
  const [isProctoringEnabled, setIsProctoringEnabled] = useState<boolean>(false);
  const [startError, setStartError] = useState<string | null>(null);
  const [checkoutTarget, setCheckoutTarget] = useState<VietQrCheckoutTarget | null>(null);

  const {
    data: lobbyData,
    loading,
    error: loadError,
    reload: loadLobbyData
  } = useAsyncResource(
    async (): Promise<LobbyData> => {
      const [examsRes, windowsRes] = await Promise.all([
        fetchPublicExams(0, 50),
        fetchPublicExamWindows()
      ]);
      return {
        exams: examsRes.content || [],
        windows: windowsRes || []
      };
    },
    [],
    {
      initialData: INITIAL_LOBBY_DATA,
      fallbackError: 'Không thể tải danh sách đề thi và ca thi.'
    }
  );

  const { exams, windows } = lobbyData;

  const handleStartExam = async (
    exam: PublicExamSummary,
    mode: StudentExamMode = 'MOCK_EXAM',
    examWindowId?: number
  ) => {
    try {
      setStartError(null);
      setStartingId(exam.id);
      const effectiveMode: StudentExamMode =
        mode === 'MOCK_EXAM' && isProctoringEnabled ? 'SCHEDULED_MOCK' : mode;
      const session = await startStudentSession({
        examId: exam.id,
        mode: effectiveMode,
        totalQuestions: exam.questionCount,
        examWindowId
      });
      onStartExam(session, exam.title, exam.durationMinutes);
    } catch (err: unknown) {
      setStartError(getErrorMessage(err, 'Không thể bắt đầu phiên thi. Vui lòng thử lại.'));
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
      toast(
        'info',
        'Tài khoản quản trị không thể tự tạo đơn VietQR. Vui lòng dùng tài khoản Thí sinh hoặc cấp quyền ở mục Đơn hàng.'
      );
      return;
    }
    setCheckoutTarget({
      type: 'EXAM',
      examId: exam.id,
      title: exam.title,
      price: exam.price
    });
  };

  const filteredExams = exams.filter((e) => {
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
            Môi trường thi chuẩn hóa theo quy định tuyển sinh đại học của Bộ Giáo dục &amp; Đào tạo.
            Đồng hồ Web Worker độc lập, tự động lưu câu trả lời mỗi 15 giây và chấm điểm phân hóa 4
            phần chuẩn V-SAT 2026.
          </p>
        </div>
      </div>

      <VsatSpecOverviewGrid />

      <ProctoringModeBar
        enabled={isProctoringEnabled}
        onToggle={() => setIsProctoringEnabled((prev) => !prev)}
      />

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
            onClick={() => void loadLobbyData()}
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

      <ActiveWindowsGrid
        windows={windows}
        exams={exams}
        disabled={startingId !== null}
        onJoinWindow={(exam, mode, windowId) => void handleStartExam(exam, mode, windowId)}
      />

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

          <div className="flex items-center gap-1.5 overflow-x-auto pb-1 max-w-full">
            {SUBJECT_FILTERS.map((sub) => (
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
            <span className="material-symbols-outlined text-3xl animate-spin text-primary">
              sync
            </span>
            <p className="text-sm">Đang tải danh sách đề thi V-SAT...</p>
          </div>
        ) : filteredExams.length === 0 ? (
          <div className="p-12 rounded-xl bg-surface-container-lowest border border-outline-variant/30 text-center text-on-surface-variant">
            <span className="material-symbols-outlined text-4xl text-outline mb-2">
              find_in_page
            </span>
            <p className="text-sm">Không tìm thấy đề thi phù hợp với bộ lọc môn học.</p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
            {filteredExams.map((exam) => (
              <PublicExamCard
                key={exam.id}
                exam={exam}
                startingId={startingId}
                onStartExam={(item) => void handleStartExam(item, 'MOCK_EXAM')}
                onUnlockExam={handleUnlockExam}
                onViewPricing={() => navigate('/student/pricing')}
              />
            ))}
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
