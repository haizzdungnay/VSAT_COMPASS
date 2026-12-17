package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.TopicApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.SubtopicResponse;
import com.example.v_sat_compass.data.model.TopicResponse;

import java.util.List;

import retrofit2.Call;

public class TopicRepository {

    private final TopicApi api;

    public TopicRepository() {
        this(ApiClient.getClient().create(TopicApi.class));
    }

    public TopicRepository(TopicApi api) {
        this.api = api;
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(TopicError error);
    }

    public static class TopicError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public TopicError(Type type, int statusCode, String code, String message) {
            this.type = type;
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
        }

        public Type getType() {
            return type;
        }

        public int getStatusCode() {
            return statusCode;
        }

        public String getCode() {
            return code;
        }

        public String getMessage() {
            return message;
        }
    }

    public void listTopics(
            Long subjectId,
            RepositoryCallback<List<TopicResponse>> callback
    ) {
        enqueue(api.listTopics(subjectId), callback);
    }

    public void listSubtopics(
            Long subjectId,
            Long topicId,
            RepositoryCallback<List<SubtopicResponse>> callback
    ) {
        enqueue(api.listSubtopics(subjectId, topicId), callback);
    }

    private <T> void enqueue(Call<ApiResponse<T>> call, RepositoryCallback<T> callback) {
        ApiCallHelper.enqueue(
                call,
                false,
                callback::onSuccess,
                TopicRepository::toError,
                callback::onError
        );
    }

    private static TopicError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        TopicError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? TopicError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? TopicError.Type.SERVER
                : TopicError.Type.HTTP);
        return new TopicError(type, statusCode, code, message);
    }
}
