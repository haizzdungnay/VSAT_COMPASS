package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.v_sat_compass.BuildConfig;
import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.ExamApi;
import com.example.v_sat_compass.data.local.LocalExamDataSource;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.Exam;
import com.example.v_sat_compass.data.model.PublicExamDetailResponse;
import com.example.v_sat_compass.data.model.PublicExamSummaryResponse;
import com.example.v_sat_compass.data.model.SubjectResponse;
import com.example.v_sat_compass.data.model.admin.PageResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

public class ExamRepository {

    private static ExamRepository instance;

    private final ExamApi examApi;
    private final SubjectRepository subjectRepository;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Executor resultPoster;
    private Map<Long, String> subjectNameCache;

    public ExamRepository() {
        this(ApiClient.getClient().create(ExamApi.class), new SubjectRepository());
    }

    public ExamRepository(ExamApi examApi, SubjectRepository subjectRepository) {
        this(examApi, subjectRepository, createMainThreadPoster());
    }

    ExamRepository(ExamApi examApi, SubjectRepository subjectRepository, Executor resultPoster) {
        this.examApi = examApi;
        this.subjectRepository = subjectRepository;
        this.resultPoster = resultPoster;
    }

    private static Executor createMainThreadPoster() {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler::post;
    }

    public static synchronized ExamRepository getInstance() {
        if (instance == null) {
            instance = new ExamRepository();
        }
        return instance;
    }

    public interface ExamsCallback {
        void onSuccess(List<Exam> exams);
        void onError(String message);
    }

    public interface ExamCallback {
        void onSuccess(Exam exam);
        void onError(String message);
    }

    public void loadPublishedExams(Long subjectId, ExamsCallback callback) {
        ioExecutor.execute(() -> {
            try {
                Response<ApiResponse<PageResponse<PublicExamSummaryResponse>>> response =
                        examApi.getPublishedExams(subjectId, 0, 100).execute();
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    PageResponse<PublicExamSummaryResponse> page = response.body().getData();
                    List<Exam> exams = mapSummaries(page != null ? page.getContent() : null);
                    resultPoster.execute(() -> callback.onSuccess(exams));
                    return;
                }
                String err = ApiErrorParser.extractMessage(response, "Không tải được danh sách đề thi");
                resultPoster.execute(() -> callback.onError(err));
            } catch (IOException e) {
                String err = ApiErrorParser.safeNetworkMessage(e, "Lỗi mạng");
                resultPoster.execute(() -> callback.onError(err));
            }
        });
    }

    public void loadExamDetail(long examId, ExamCallback callback) {
        ioExecutor.execute(() -> {
            try {
                Response<ApiResponse<PublicExamDetailResponse>> response =
                        examApi.getExamDetail(examId).execute();
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    Exam exam = mapDetail(response.body().getData());
                    resultPoster.execute(() -> callback.onSuccess(exam));
                    return;
                }
                String err = ApiErrorParser.extractMessage(response, "Không tải được chi tiết đề thi");
                resultPoster.execute(() -> callback.onError(err));
            } catch (IOException e) {
                String err = ApiErrorParser.safeNetworkMessage(e, "Lỗi mạng");
                resultPoster.execute(() -> callback.onError(err));
            }
        });
    }

    public Exam getLocalExamDetail(Context context, long examId) {
        if (!BuildConfig.DEBUG) {
            return null;
        }
        return LocalExamDataSource.getInstance().getExamDetail(context, examId);
    }

    public List<Exam> getLocalPublishedExams(Context context) {
        if (!BuildConfig.DEBUG) {
            return Collections.emptyList();
        }
        return LocalExamDataSource.getInstance().getPublishedExams(context);
    }

    private List<Exam> mapSummaries(List<PublicExamSummaryResponse> summaries) {
        ensureSubjectCache();
        List<Exam> exams = new ArrayList<>();
        if (summaries == null) {
            return exams;
        }
        for (PublicExamSummaryResponse summary : summaries) {
            if (summary != null) {
                exams.add(buildExam(
                        summary.getId(),
                        summary.getTitle(),
                        summary.getDescription(),
                        summary.getExamCode(),
                        summary.getSubjectId(),
                        summary.getQuestionCount(),
                        summary.getDurationMinutes(),
                        summary.getPricingType(),
                        summary.getPrice(),
                        summary.getHasAccess(),
                        summary.getExamMode(),
                        summary.getDifficulty()
                ));
            }
        }
        return exams;
    }

    private Exam mapDetail(PublicExamDetailResponse detail) {
        ensureSubjectCache();
        return buildExam(
                detail.getId(),
                detail.getTitle(),
                detail.getDescription(),
                detail.getExamCode(),
                detail.getSubjectId(),
                detail.getQuestionCount(),
                detail.getDurationMinutes(),
                detail.getPricingType(),
                detail.getPrice(),
                detail.getHasAccess(),
                detail.getExamMode(),
                detail.getDifficulty()
        );
    }

    private Exam buildExam(
            Long id,
            String title,
            String description,
            String examCode,
            Long subjectId,
            int questionCount,
            int durationMinutes,
            String pricingType,
            Long price,
            Boolean hasAccess,
            String examMode,
            String difficulty
    ) {
        Exam exam = new Exam();
        exam.setId(id);
        exam.setTitle(title);
        exam.setDescription(description);
        exam.setExamCode(examCode);
        exam.setSubjectId(subjectId);
        exam.setTotalQuestions(questionCount);
        exam.setDurationMinutes(durationMinutes);
        exam.setPricingType(pricingType);
        exam.setPrice(price);
        exam.setHasAccess(hasAccess);
        exam.setExamMode(examMode);
        exam.setDifficulty(difficulty);
        String subjectName = resolveSubjectName(subjectId);
        if (!subjectName.isEmpty()) {
            exam.setSubjectName(subjectName);
        }
        return exam;
    }

    private void ensureSubjectCache() {
        if (subjectNameCache != null && !subjectNameCache.isEmpty()) {
            return;
        }
        try {
            Response<ApiResponse<List<SubjectResponse>>> response = subjectRepository.loadSubjectsSync();
            if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                List<SubjectResponse> subjects = response.body().getData();
                if (subjects != null && !subjects.isEmpty()) {
                    Map<Long, String> loaded = new HashMap<>();
                    for (SubjectResponse subject : subjects) {
                        if (subject != null && subject.getId() != null && subject.getName() != null) {
                            loaded.put(subject.getId(), subject.getName());
                        }
                    }
                    if (!loaded.isEmpty()) {
                        subjectNameCache = loaded;
                    }
                }
            }
        } catch (IOException ignored) {
            // Never poison subjectNameCache with an empty map on offline/transient failure.
        }
    }

    private String resolveSubjectName(Long subjectId) {
        if (subjectId == null || subjectNameCache == null) {
            return "";
        }
        String name = subjectNameCache.get(subjectId);
        return name != null ? name : "";
    }
}
