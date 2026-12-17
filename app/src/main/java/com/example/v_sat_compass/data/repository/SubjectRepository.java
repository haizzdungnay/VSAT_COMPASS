package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.SubjectApi;
import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.SubjectResponse;

import java.io.IOException;
import java.util.List;

import retrofit2.Response;

public class SubjectRepository {

    private final SubjectApi subjectApi;

    public SubjectRepository() {
        this(ApiClient.getClient().create(SubjectApi.class));
    }

    public SubjectRepository(SubjectApi subjectApi) {
        this.subjectApi = subjectApi;
    }

    public interface SubjectCallback {
        void onSuccess(List<SubjectResponse> subjects);
        void onError(SubjectError error);
    }

    public static class SubjectError {
        public enum Type {
            HTTP,
            SERVER,
            NETWORK
        }

        private final Type type;
        private final int statusCode;
        private final String code;
        private final String message;

        public SubjectError(Type type, int statusCode, String code, String message) {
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

    public Response<ApiResponse<List<SubjectResponse>>> loadSubjectsSync() throws IOException {
        return subjectApi.getSubjects().execute();
    }

    public void getSubjects(SubjectCallback callback) {
        ApiCallHelper.enqueue(
                subjectApi.getSubjects(),
                false,
                callback::onSuccess,
                SubjectRepository::toError,
                callback::onError
        );
    }

    private static SubjectError toError(
            ApiCallHelper.ErrorKind kind,
            int statusCode,
            String code,
            String message
    ) {
        SubjectError.Type type = kind == ApiCallHelper.ErrorKind.NETWORK
                ? SubjectError.Type.NETWORK
                : (kind == ApiCallHelper.ErrorKind.SERVER
                ? SubjectError.Type.SERVER
                : SubjectError.Type.HTTP);
        return new SubjectError(type, statusCode, code, message);
    }
}
