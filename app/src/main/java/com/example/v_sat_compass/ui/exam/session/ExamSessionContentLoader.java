package com.example.v_sat_compass.ui.exam.session;

import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.data.repository.ExamSessionRepository;
import com.example.v_sat_compass.data.repository.OfflineExamRepository;
import com.example.v_sat_compass.data.repository.SessionContentRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * Coordinates exam session startup (offline bundle, backend content, local/hybrid)
 * and per-question content loading for {@link ExamSessionActivity}.
 */
public class ExamSessionContentLoader {

    private static final String TAG = "ExamSessionLoader";

    public interface Host {
        boolean isAlive();
        void onSyncStatusChanged(boolean onlineSyncEnabled);
        void onRemoteSessionStarted();
        void onQuestionsReady(boolean startTimer);
        void onLoadingPlaceholder(@StringRes int textResId);
        void onQuestionLoaded(@Nullable ExamQuestionModel model, @NonNull String emptyMessage);
        void onQuestionLoadError(@NonNull String message);
        void onEmptyExam(@NonNull String message);
        void onFatalStartError(@NonNull String message, boolean longToast);
    }

    private final Context context;
    private final long examId;
    private final boolean clientSideProcessing;
    private final boolean backendExamContent;
    private final ExamSessionRepository sessionRepository;
    private final SessionContentRepository sessionContentRepository;
    private final OfflineExamRepository offlineExamRepository;
    private final ExamSessionStateStore state;
    private final Host host;

    private int offlineQuestionLoadGeneration;

    public ExamSessionContentLoader(
            @NonNull Context context,
            long examId,
            boolean clientSideProcessing,
            boolean backendExamContent,
            @NonNull ExamSessionRepository sessionRepository,
            @NonNull SessionContentRepository sessionContentRepository,
            @NonNull OfflineExamRepository offlineExamRepository,
            @NonNull ExamSessionStateStore state,
            @NonNull Host host
    ) {
        this.context = context;
        this.examId = examId;
        this.clientSideProcessing = clientSideProcessing;
        this.backendExamContent = backendExamContent;
        this.sessionRepository = sessionRepository;
        this.sessionContentRepository = sessionContentRepository;
        this.offlineExamRepository = offlineExamRepository;
        this.state = state;
        this.host = host;
    }

    public void startSession() {
        state.setSessionStartMillis(System.currentTimeMillis());

        if (offlineExamRepository.isDownloaded(context, examId)) {
            startOfflineDownloadedSession();
            return;
        }
        if (backendExamContent) {
            startBackendContentSession();
            return;
        }
        if (clientSideProcessing) {
            startLocalSession();
            tryBootstrapRemoteSession();
            return;
        }

        sessionRepository.startSession(examId, new ExamSessionRepository.SessionCallback<ExamSession>() {
            @Override
            public void onSuccess(ExamSession session) {
                if (!host.isAlive()) return;
                applyStartedRemoteSession(session);
                if (state.getQuestionIds().isEmpty()) {
                    loadExamDetailFromLocal(false);
                    return;
                }
                host.onQuestionsReady(true);
            }

            @Override
            public void onError(ExamSessionRepository.SessionError error) {
                if (!host.isAlive()) return;
                if (error != null && error.isNetworkError()) {
                    startLocalSession();
                } else {
                    String msg = ExamSessionSubmitter.resolveSessionErrorMessage(
                            error, "Không thể bắt đầu bài thi");
                    host.onFatalStartError(msg, true);
                }
            }
        });
    }

    public void loadQuestionAt(int index, @NonNull Long questionId) {
        if (backendExamContent && state.hasRemoteSession()) {
            loadBackendQuestion(questionId, index);
            return;
        }
        Question cached = state.getQuestionCache().get(questionId);
        if (cached != null) {
            host.onQuestionLoaded(ExamQuestionMapper.fromQuestion(cached), "Không thể tải câu hỏi");
            return;
        }
        if (clientSideProcessing || !state.hasRemoteSession()) {
            if (state.isOfflineDownloadedSession()) {
                loadDownloadedQuestionAsync(index, questionId);
                return;
            }
            Question localQuestion = LocalExamDataSource.getInstance().getQuestion(context, questionId);
            if (localQuestion != null) {
                state.getQuestionCache().put(questionId, localQuestion);
                host.onQuestionLoaded(ExamQuestionMapper.fromQuestion(localQuestion), "Không thể tải câu hỏi");
            } else {
                Toast.makeText(context, "Không tìm thấy câu hỏi cục bộ", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        sessionRepository.getSessionQuestion(state.getSessionId(), questionId,
                new ExamSessionRepository.SessionCallback<Question>() {
                    @Override
                    public void onSuccess(Question loaded) {
                        if (!host.isAlive()) return;
                        if (loaded != null) {
                            state.getQuestionCache().put(questionId, loaded);
                        }
                        if (state.getCurrentIndex() != index) return;
                        host.onQuestionLoaded(ExamQuestionMapper.fromQuestion(loaded), "Không thể tải câu hỏi");
                    }

                    @Override
                    public void onError(ExamSessionRepository.SessionError error) {
                        if (!host.isAlive() || state.getCurrentIndex() != index) return;
                        Question local = LocalExamDataSource.getInstance().getQuestion(context, questionId);
                        if (local != null) {
                            state.getQuestionCache().put(questionId, local);
                            host.onQuestionLoaded(ExamQuestionMapper.fromQuestion(local), "Không thể tải câu hỏi");
                        } else {
                            Toast.makeText(context, "Lỗi tải câu hỏi", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    private void startBackendContentSession() {
        sessionRepository.startSession(examId, new ExamSessionRepository.SessionCallback<ExamSession>() {
            @Override
            public void onSuccess(ExamSession session) {
                if (!host.isAlive()) return;
                applyStartedRemoteSession(session);
                Log.d(TAG, "startBackendContentSession OK sessionId=" + state.getSessionId()
                        + " questionIds=" + state.getQuestionIds());
                if (state.getQuestionIds().isEmpty()) {
                    host.onEmptyExam("Đề thi này hiện chưa có câu hỏi nào.");
                    return;
                }
                host.onQuestionsReady(true);
            }

            @Override
            public void onError(ExamSessionRepository.SessionError error) {
                if (!host.isAlive()) return;
                if (error != null && error.isNetworkError()) {
                    host.onFatalStartError(context.getString(R.string.exam_start_backend_error), false);
                    return;
                }
                String fallback = (error != null && error.hasStatusCode(403))
                        ? "Đề thi này yêu cầu mở khóa trước khi làm bài"
                        : context.getString(R.string.exam_start_backend_error);
                String errMsg = ExamSessionSubmitter.resolveSessionErrorMessage(error, fallback);
                Log.w(TAG, "startBackendContentSession failed status="
                        + (error != null ? error.getStatusCode() : -1) + " errMsg=" + errMsg);
                host.onFatalStartError(errMsg, true);
            }
        });
    }

    private void applyStartedRemoteSession(ExamSession session) {
        state.setSessionId(session.getId());
        state.setVariantCode(session.getVariantCode());
        state.setHasRemoteSession(true);
        host.onSyncStatusChanged(true);
        host.onRemoteSessionStarted();
        state.setQuestionIds(session.getOrderedQuestionIds());
    }

    private void startLocalSession() {
        state.setHasRemoteSession(false);
        state.setSessionId(System.currentTimeMillis());
        host.onSyncStatusChanged(false);
        loadExamDetailFromLocal(true);
    }

    private void startOfflineDownloadedSession() {
        state.setOfflineDownloadedSession(true);
        state.setHasRemoteSession(false);
        state.setSessionId(System.currentTimeMillis());
        host.onSyncStatusChanged(false);
        loadExamDetailFromDownloadedAsync(true);
    }

    private void tryBootstrapRemoteSession() {
        sessionRepository.startSession(examId, new ExamSessionRepository.SessionCallback<ExamSession>() {
            @Override
            public void onSuccess(ExamSession remoteSession) {
                if (!host.isAlive() || remoteSession == null || remoteSession.getId() == null) return;
                state.setSessionId(remoteSession.getId());
                state.setVariantCode(remoteSession.getVariantCode());
                state.setHasRemoteSession(true);
                host.onSyncStatusChanged(true);
            }

            @Override
            public void onError(ExamSessionRepository.SessionError error) {
                if (!host.isAlive()) return;
                host.onSyncStatusChanged(false);
            }
        });
    }

    private void loadExamDetailFromLocal(boolean startTimerAfterLoad) {
        if (state.isOfflineDownloadedSession()) {
            loadExamDetailFromDownloadedAsync(false);
            return;
        }
        Exam exam = LocalExamDataSource.getInstance().getExamDetail(context, examId);
        if (exam == null || exam.getQuestions() == null || exam.getQuestions().isEmpty()) {
            host.onEmptyExam("Không có dữ liệu đề thi cục bộ");
            return;
        }
        List<Long> ids = new ArrayList<>();
        for (Exam.ExamQuestion q : exam.getQuestions()) {
            ids.add(q.getQuestionId());
        }
        if (ids.isEmpty()) {
            host.onEmptyExam("Đề thi này hiện chưa có câu hỏi nào.");
            return;
        }
        state.setQuestionIds(ids);
        host.onQuestionsReady(startTimerAfterLoad);
    }

    private void loadExamDetailFromDownloadedAsync(boolean startTimerAfterLoad) {
        host.onLoadingPlaceholder(R.string.exam_loading_offline);
        offlineExamRepository.loadQuestionIds(context, examId, downloadedQuestionIds -> {
            if (!host.isAlive()) return;
            if (downloadedQuestionIds == null || downloadedQuestionIds.isEmpty()) {
                host.onEmptyExam(context.getString(R.string.exam_empty_offline));
                return;
            }
            state.setQuestionIds(downloadedQuestionIds);
            host.onQuestionsReady(startTimerAfterLoad);
        });
    }

    private void loadDownloadedQuestionAsync(int requestedIndex, Long questionId) {
        int generation = ++offlineQuestionLoadGeneration;
        state.setCurrentModel(null);
        host.onLoadingPlaceholder(R.string.exam_loading_question_offline);
        offlineExamRepository.loadQuestion(context, examId, questionId, localQuestion -> {
            if (!host.isAlive() || generation != offlineQuestionLoadGeneration
                    || !isStillAtQuestion(requestedIndex, questionId)) {
                return;
            }
            if (localQuestion != null) {
                state.getQuestionCache().put(questionId, localQuestion);
                host.onQuestionLoaded(ExamQuestionMapper.fromQuestion(localQuestion), "Không thể tải câu hỏi");
            } else {
                Toast.makeText(context, R.string.exam_not_found_question_offline, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadBackendQuestion(Long questionId, int expectedIndex) {
        Long sessionId = state.getSessionId();
        if (sessionId == null) {
            String msg = context.getString(R.string.exam_no_backend_session);
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
            host.onQuestionLoadError(msg);
            return;
        }
        SessionQuestionContentResponse cached = state.getBackendQuestionCache().get(questionId);
        if (cached != null) {
            host.onQuestionLoaded(
                    ExamQuestionMapper.fromSessionContent(cached),
                    "Không thể tải nội dung câu hỏi từ máy chủ"
            );
            return;
        }

        Log.d(TAG, "loadBackendQuestion sessionId=" + sessionId + " questionId=" + questionId);
        sessionContentRepository.getQuestion(sessionId, questionId,
                new SessionContentRepository.RepositoryCallback<SessionQuestionContentResponse>() {
                    @Override
                    public void onSuccess(SessionQuestionContentResponse data) {
                        if (data != null) {
                            state.getBackendQuestionCache().put(questionId, data);
                        }
                        if (!host.isAlive() || !isStillAtQuestion(expectedIndex, questionId)) return;
                        host.onQuestionLoaded(
                                ExamQuestionMapper.fromSessionContent(data),
                                "Không thể tải nội dung câu hỏi từ máy chủ"
                        );
                    }

                    @Override
                    public void onError(SessionContentRepository.SessionContentError error) {
                        if (!host.isAlive() || state.getCurrentIndex() != expectedIndex) return;
                        String message = error != null && error.getMessage() != null
                                ? error.getMessage()
                                : context.getString(R.string.exam_load_question_error);
                        Log.w(TAG, "loadBackendQuestion failed q=" + questionId + " msg=" + message);
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                        host.onQuestionLoadError("Lỗi tải câu hỏi: " + message);
                    }
                });
    }

    private boolean isStillAtQuestion(int expectedIndex, Long questionId) {
        List<Long> ids = state.getQuestionIds();
        int idx = state.getCurrentIndex();
        return idx == expectedIndex && idx >= 0 && idx < ids.size() && questionId.equals(ids.get(idx));
    }
}
