import React, { useState } from 'react';
import type {
  DeliveryMode,
  ExamItem,
  ExamScheduleItem,
  ResultReleasePolicy
} from '../../types/exam';
import {
  createSchedule,
  deleteSchedule,
  fetchExams,
  fetchSchedules,
  releaseScheduleResults,
  updateScheduleStatus
} from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';
import {
  generateUniqueWindowCode,
  getDefaultScheduleTimes,
  validateScheduleTimes
} from './scheduleUtils';
import { SchedulesTable } from './SchedulesTable';
import { CreateScheduleModal } from './CreateScheduleModal';

interface SchedulesPageProps {
  onViewSessions?: (windowId: number) => void;
}

const FILTER_TABS = [
  { key: 'ALL', label: 'Tất cả ca thi' },
  { key: 'RUNNING', label: 'Đang mở (Active)' },
  { key: 'UPCOMING', label: 'Sắp diễn ra' },
  { key: 'CLOSED', label: 'Đã đóng' }
] as const;

export const SchedulesPage: React.FC<SchedulesPageProps> = ({ onViewSessions }) => {
  const { toast, confirm } = useFeedback();
  const [filterStatus, setFilterStatus] = useState<string>('ALL');
  const [showModal, setShowModal] = useState<boolean>(false);
  const [submitting, setSubmitting] = useState<boolean>(false);
  const [formError, setFormError] = useState<string | null>(null);

  const defaultTimes = getDefaultScheduleTimes();
  const [selectedExamId, setSelectedExamId] = useState<number | null>(null);
  const [windowCode, setWindowCode] = useState<string>('');
  const [name, setName] = useState<string>('');
  const [mode, setMode] = useState<DeliveryMode>('SCHEDULED_MOCK');
  const [startAt, setStartAt] = useState<string>(defaultTimes.start);
  const [endAt, setEndAt] = useState<string>(defaultTimes.end);
  const [gracePeriodMinutes, setGracePeriodMinutes] = useState<number>(15);
  const [maxAttempts, setMaxAttempts] = useState<number>(1);
  const [resultPolicy, setResultPolicy] = useState<ResultReleasePolicy>('AFTER_WINDOW_FULL');

  const {
    data: schedules,
    loading,
    error: apiError,
    reload: refreshSchedules
  } = useAsyncResource<ExamScheduleItem[]>(() => fetchSchedules(), [], {
    initialData: [],
    resetOnError: true,
    fallbackError: 'Không thể tải danh sách ca thi'
  });

  const { data: availableExams } = useAsyncResource<ExamItem[]>(() => fetchExams(), [], {
    initialData: [],
    resetOnError: true
  });

  const effectiveExamId = selectedExamId ?? availableExams[0]?.id ?? 1;

  const openCreateModal = () => {
    const freshTimes = getDefaultScheduleTimes();
    const activeExam = availableExams.find((e) => e.id === effectiveExamId) || availableExams[0];
    if (activeExam) {
      setSelectedExamId(activeExam.id);
      setWindowCode(generateUniqueWindowCode(activeExam.subjectId));
      setName(`Ca thi Khảo sát ${activeExam.title}`);
    } else {
      setWindowCode(generateUniqueWindowCode());
    }
    setStartAt(freshTimes.start);
    setEndAt(freshTimes.end);
    setFormError(null);
    setShowModal(true);
  };

  const handleExamChange = (examId: number) => {
    setSelectedExamId(examId);
    const ex = availableExams.find((e) => e.id === examId);
    if (ex) {
      setWindowCode(generateUniqueWindowCode(ex.subjectId));
      setName(`Ca thi Khảo sát ${ex.title}`);
    }
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);

    const validation = validateScheduleTimes(startAt, endAt);
    if (!validation.valid || !validation.startIso || !validation.endIso) {
      const msg = validation.error || 'Thời gian ca thi không hợp lệ.';
      setFormError(msg);
      toast('warning', msg);
      return;
    }

    setSubmitting(true);
    try {
      await createSchedule({
        examId: effectiveExamId,
        windowCode: windowCode.trim(),
        title: name.trim(),
        mode,
        startAt: validation.startIso,
        endAt: validation.endIso,
        gracePeriodMinutes,
        maxAttempts,
        resultPolicy,
        hardStopAtEnd: true,
        allowOffline: false
      });
      setShowModal(false);
      toast('success', 'Đã tạo ca thi mới thành công.');
      await refreshSchedules();
    } catch (err: unknown) {
      const msg = getErrorMessage(err, 'Có lỗi xảy ra khi tạo ca thi');
      setFormError(msg);
      toast('error', msg);
    } finally {
      setSubmitting(false);
    }
  };

  const handleDelete = async (id: number) => {
    const confirmed = await confirm({
      title: 'Xóa ca thi',
      message: 'Bạn có chắc chắn muốn xóa ca thi này không?',
      confirmText: 'Xóa ca thi',
      danger: true
    });
    if (!confirmed) return;
    try {
      await deleteSchedule(id);
      toast('success', 'Đã xóa ca thi.');
      await refreshSchedules();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể xóa ca thi'));
    }
  };

  const handleStatusChange = async (id: number, newStatus: 'UPCOMING' | 'RUNNING' | 'CLOSED') => {
    try {
      await updateScheduleStatus(id, newStatus);
      toast('success', 'Đã cập nhật trạng thái ca thi.');
      await refreshSchedules();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể đổi trạng thái ca thi'));
    }
  };

  const handleToggleResultsRelease = async (id: number, released: boolean) => {
    try {
      await releaseScheduleResults(id, released);
      toast('success', released ? 'Đã công bố kết quả ca thi.' : 'Đã tạm ẩn kết quả ca thi.');
      await refreshSchedules();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể cập nhật trạng thái công bố kết quả'));
    }
  };

  const filtered = schedules.filter((s) => filterStatus === 'ALL' || s.status === filterStatus);
  const runningCount = schedules.filter((s) => s.status === 'RUNNING').length;
  const totalCandidates = schedules.reduce((acc, s) => acc + (s.activeCandidates || 0), 0);
  const totalSubmissions = schedules.reduce((acc, s) => acc + (s.totalSubmissions || 0), 0);

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[32px]">
              pending_actions
            </span>
            Ca thi & Lịch thi (Exam Windows)
          </h1>
          <p className="text-body-md text-outline mt-1">
            Thiết lập phòng thi trực tuyến, quản lý giờ mở/đóng ca và chính sách công bố điểm số
            V-SAT.
          </p>
        </div>

        <button
          type="button"
          onClick={openCreateModal}
          className="flex items-center gap-2 px-5 py-2.5 bg-primary text-on-primary hover:bg-primary/90 rounded-xl font-label-md font-semibold transition shadow-sm"
        >
          <span className="material-symbols-outlined text-[20px]">add_circle</span>
          Tạo ca thi mới
        </button>
      </div>

      {apiError && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-red-600">error</span>
            <span>{apiError}</span>
          </div>
          <button
            type="button"
            onClick={() => void refreshSchedules()}
            className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-bold hover:bg-red-700"
          >
            Thử lại
          </button>
        </div>
      )}

      <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Tổng số ca thi</span>
          <div className="font-headline-lg font-bold text-on-surface mt-1">{schedules.length}</div>
        </div>

        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-emerald-500/20 bg-emerald-500/5 shadow-sm">
          <span className="font-label-sm uppercase text-emerald-800">Đang diễn ra (Active)</span>
          <div className="font-headline-lg font-bold text-emerald-700 mt-1 flex items-center gap-2">
            {runningCount}
            <span className="w-2.5 h-2.5 rounded-full bg-emerald-600" />
          </div>
        </div>

        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Thí sinh đang thi</span>
          <div className="font-headline-lg font-bold text-primary mt-1">{totalCandidates}</div>
        </div>

        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30 shadow-sm">
          <span className="font-label-sm uppercase text-outline">Lượt nộp bài</span>
          <div className="font-headline-lg font-bold text-on-surface mt-1">{totalSubmissions}</div>
        </div>
      </div>

      <div className="flex flex-wrap gap-2">
        {FILTER_TABS.map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => setFilterStatus(tab.key)}
            className={`px-4 py-2 rounded-xl font-label-md font-medium transition-colors border ${
              filterStatus === tab.key
                ? 'bg-primary-container text-on-primary-container border-primary font-semibold'
                : 'bg-surface-container-lowest text-on-surface-variant hover:bg-surface-container-high border-outline-variant/30'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <SchedulesTable
        schedules={filtered}
        loading={loading}
        onStatusChange={(id, status) => void handleStatusChange(id, status)}
        onToggleResultsRelease={(id, released) => void handleToggleResultsRelease(id, released)}
        onDelete={(id) => void handleDelete(id)}
        onViewSessions={onViewSessions}
      />

      <CreateScheduleModal
        isOpen={showModal}
        availableExams={availableExams}
        selectedExamId={effectiveExamId}
        windowCode={windowCode}
        name={name}
        mode={mode}
        startAt={startAt}
        endAt={endAt}
        gracePeriodMinutes={gracePeriodMinutes}
        maxAttempts={maxAttempts}
        resultPolicy={resultPolicy}
        submitting={submitting}
        formError={formError}
        onClose={() => setShowModal(false)}
        onExamChange={handleExamChange}
        onWindowCodeChange={setWindowCode}
        onNameChange={setName}
        onModeChange={setMode}
        onStartAtChange={setStartAt}
        onEndAtChange={setEndAt}
        onGracePeriodChange={setGracePeriodMinutes}
        onMaxAttemptsChange={setMaxAttempts}
        onResultPolicyChange={setResultPolicy}
        onSubmit={(e) => void handleCreate(e)}
      />
    </div>
  );
};
