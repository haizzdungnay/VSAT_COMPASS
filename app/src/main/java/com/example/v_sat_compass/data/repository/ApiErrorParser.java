package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Centralized parser for backend error envelopes across all repositories and UI callers.
 * Supports both nested {@code error.code / error.message} and top-level {@code code / message}
 * payloads without leaking raw JSON or HTML error bodies to the UI.
 */
public final class ApiErrorParser {

    private ApiErrorParser() {}

    public static final class ParsedApiError {
        private final int statusCode;
        private final String code;
        private final String message;
        private final boolean serverError;

        public ParsedApiError(int statusCode, String code, String message, boolean serverError) {
            this.statusCode = statusCode;
            this.code = code;
            this.message = message;
            this.serverError = serverError;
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

        public boolean isServerError() {
            return serverError;
        }

        public boolean isHttpError() {
            return !serverError && statusCode >= 400;
        }
    }

    public static ParsedApiError parseResponse(Response<?> response, String fallback) {
        if (response == null) {
            return new ParsedApiError(0, null, fallback, false);
        }
        int statusCode = response.code();
        boolean serverError = statusCode >= 500;

        if (response.body() instanceof ApiResponse<?>) {
            ApiResponse<?> apiBody = (ApiResponse<?>) response.body();
            ParsedApiError bodyError = parseBodyError(apiBody, statusCode, null);
            if (bodyError.getCode() != null || bodyError.getMessage() != null) {
                return new ParsedApiError(
                        statusCode,
                        bodyError.getCode(),
                        bodyError.getMessage() != null ? bodyError.getMessage() : fallback,
                        serverError
                );
            }
        }

        ResponseBody errorBody = response.errorBody();
        if (errorBody != null) {
            try {
                String raw = errorBody.string();
                return parseJson(statusCode, raw, fallback);
            } catch (IOException ignored) {
                // Error stream could not be read; fall back to default error message.
            }
        }

        return new ParsedApiError(statusCode, null, fallback, serverError);
    }

    public static ParsedApiError parseBodyError(
            ApiResponse<?> body,
            int statusCode,
            String fallback
    ) {
        String code = null;
        String message = null;
        if (body != null) {
            ApiResponse.ErrorInfo err = body.getError();
            if (err != null) {
                code = trimToNull(err.getCode());
                message = trimToNull(err.getMessage());
            }
            if (message == null) {
                message = trimToNull(body.getMessage());
            }
        }
        return new ParsedApiError(
                statusCode,
                code,
                message != null ? message : fallback,
                statusCode >= 500
        );
    }

    public static ParsedApiError parseJson(int statusCode, String rawJson, String fallback) {
        boolean serverError = statusCode >= 500;
        String trimmed = trimToNull(rawJson);
        if (trimmed == null) {
            return new ParsedApiError(statusCode, null, fallback, serverError);
        }

        try {
            JsonElement parsed = SharedGson.get().fromJson(trimmed, JsonElement.class);
            if (parsed == null || !parsed.isJsonObject()) {
                return new ParsedApiError(statusCode, null, fallback, serverError);
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonObject nestedError = getObject(root, "error");

            String code = getNonBlankString(nestedError, "code");
            if (code == null) {
                code = getNonBlankString(root, "code");
            }

            String message = getNonBlankString(nestedError, "message");
            if (message == null) {
                message = getNonBlankString(root, "message");
            }

            return new ParsedApiError(
                    statusCode,
                    code,
                    message != null ? message : fallback,
                    serverError
            );
        } catch (JsonParseException | IllegalStateException ignored) {
            return new ParsedApiError(statusCode, null, fallback, serverError);
        }
    }

    public static String extractMessage(Response<?> response, String fallback) {
        ParsedApiError parsed = parseResponse(response, fallback);
        return parsed.getMessage() != null ? parsed.getMessage() : fallback;
    }

    public static String extractMessageWithStatus(Response<?> response, String fallback) {
        ParsedApiError parsed = parseResponse(response, null);
        if (parsed.getMessage() != null) {
            return parsed.getMessage();
        }
        int statusCode = response != null ? response.code() : 0;
        return fallback + " (HTTP " + statusCode + ")";
    }

    public static String safeNetworkMessage(Throwable t, String fallback) {
        String msg = t != null ? trimToNull(t.getMessage()) : null;
        return msg != null ? msg : fallback;
    }

    private static JsonObject getObject(JsonObject parent, String key) {
        if (parent == null || !parent.has(key)) {
            return null;
        }
        JsonElement el = parent.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
    }

    private static String getNonBlankString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) {
            return null;
        }
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) {
            return null;
        }
        return trimToNull(el.getAsString());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
