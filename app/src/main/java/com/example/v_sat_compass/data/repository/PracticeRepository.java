package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.PracticeApi;
import com.example.v_sat_compass.data.model.PracticeGradeRequest;
import com.example.v_sat_compass.data.model.PracticeGradeResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;

import java.util.Collections;
import java.util.List;

public class PracticeRepository {

    private final PracticeApi api;

    public PracticeRepository() {
        this(ApiClient.getClient().create(PracticeApi.class));
    }

    public PracticeRepository(PracticeApi api) {
        this.api = api;
    }

    public interface QuestionsCallback {
        void onSuccess(List<SessionQuestionContentResponse> questions);
        void onError(String message);
    }

    public interface GradeCallback {
        void onSuccess(PracticeGradeResponse result);
        void onError(String message);
    }

    public void loadQuestions(
            Long subtopicId,
            Long topicId,
            String difficulty,
            int limit,
            QuestionsCallback callback
    ) {
        ApiCallHelper.enqueueSimple(
                api.getQuestions(subtopicId, topicId, difficulty, limit),
                false,
                "Không tải được câu hỏi luyện tập",
                "Lỗi kết nối",
                data -> callback.onSuccess(data != null ? data : Collections.emptyList()),
                callback::onError
        );
    }

    public void grade(long questionId, long selectedOptionId, GradeCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.grade(new PracticeGradeRequest(questionId, selectedOptionId)),
                true,
                "Không chấm được câu hỏi",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }
}
