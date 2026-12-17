package com.example.v_sat_compass.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.ExamSession;
import com.example.v_sat_compass.data.model.Question;
import com.example.v_sat_compass.data.model.session.AudioPlayResponse;
import com.example.v_sat_compass.data.model.session.SessionAnswerKeysResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;

import java.util.Collections;
import java.util.Map;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Method;

import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.GET;

public class ExamApiContractTest {

    private MockWebServer server;
    private ExamApi api;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        api = new Retrofit.Builder()
                .baseUrl(server.url("/api/v1/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ExamApi.class);
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    public void getSessionQuestionContent_usesGetSessionQuestionContentPath() throws Exception {
        enqueueData(questionJson());

        Response<ApiResponse<SessionQuestionContentResponse>> response =
                api.getSessionQuestionContent(7L, 4L).execute();
        RecordedRequest request = server.takeRequest();

        assertTrue(response.isSuccessful());
        assertNotNull(response.body());
        assertEquals(4L, response.body().getData().getId());
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/sessions/7/questions/4", request.getPath());
        assertReturnTypeContains("getSessionQuestionContent", "SessionQuestionContentResponse",
                long.class, long.class);
    }

    @Test
    public void getSessionAnswerKeys_usesGetSessionAnswerKeysPath() throws Exception {
        enqueueData(answerKeysJson());

        Response<ApiResponse<SessionAnswerKeysResponse>> response =
                api.getSessionAnswerKeys(7L).execute();
        RecordedRequest request = server.takeRequest();

        assertTrue(response.isSuccessful());
        assertNotNull(response.body());
        assertEquals(7L, response.body().getData().getSessionId());
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/sessions/7/answer-keys", request.getPath());
        assertReturnTypeContains("getSessionAnswerKeys", "SessionAnswerKeysResponse", long.class);
    }

    @Test
    public void legacyGetSessionQuestion_stillExists() throws Exception {
        Method method = ExamApi.class.getMethod("getSessionQuestion", Long.class, Long.class);

        assertNotNull(method.getAnnotation(GET.class));
        assertEquals("sessions/{sessionId}/questions/{questionId}",
                method.getAnnotation(GET.class).value());
        assertTrue(method.getGenericReturnType().getTypeName().contains("ApiResponse"));
        assertTrue(method.getGenericReturnType().getTypeName().contains(Question.class.getName()));
    }

    @Test
    public void getSessionResult_parsesReleasePolicyAndVariantFields() throws Exception {
        enqueueData("{"
                + "\"id\":7,"
                + "\"examId\":6,"
                + "\"status\":\"SUBMITTED\","
                + "\"score\":null,"
                + "\"scorePercentage\":null,"
                + "\"correctCount\":null,"
                + "\"totalQuestions\":25,"
                + "\"timeSpentSeconds\":900,"
                + "\"scoreReleased\":false,"
                + "\"answersReleased\":false,"
                + "\"resultPolicy\":\"MANUAL\","
                + "\"resultAvailableAt\":null,"
                + "\"variantId\":41,"
                + "\"variantCode\":\"101\""
                + "}");

        Response<ApiResponse<ExamSession>> response = api.getSessionResult(7L).execute();
        RecordedRequest request = server.takeRequest();

        assertTrue(response.isSuccessful());
        assertNotNull(response.body());
        ExamSession session = response.body().getData();
        assertNotNull(session);
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/sessions/7", request.getPath());
        assertFalse(session.isScoreReleased());
        assertFalse(session.isAnswersReleased());
        assertEquals("MANUAL", session.getResultPolicy());
        assertEquals(Long.valueOf(41L), session.getVariantId());
        assertEquals("101", session.getVariantCode());
        assertNull(session.getScore());
    }

    @Test
    public void audioPlaysEndpoints_getAndRecordMatchBackendContract() throws Exception {
        enqueueData("{\"g:12\":1}");
        Response<ApiResponse<Map<String, Integer>>> getResp = api.getAudioPlayCounts(7L).execute();
        RecordedRequest getReq = server.takeRequest();
        assertTrue(getResp.isSuccessful());
        assertEquals("GET", getReq.getMethod());
        assertEquals("/api/v1/sessions/7/audio-plays", getReq.getPath());
        assertEquals(Integer.valueOf(1), getResp.body().getData().get("g:12"));

        enqueueData("{\"audioKey\":\"g:12\",\"playCount\":2,\"maxPlays\":2,\"allowed\":true,"
                + "\"audioUrl\":\"https://cdn.vsatcompass.vn/audio/12.mp3\",\"expiresInSeconds\":300}");
        Response<ApiResponse<AudioPlayResponse>> postResp = api.recordAudioPlay(
                7L, Collections.singletonMap("audioKey", "g:12")).execute();
        RecordedRequest postReq = server.takeRequest();
        assertTrue(postResp.isSuccessful());
        assertEquals("POST", postReq.getMethod());
        assertEquals("/api/v1/sessions/7/audio-plays", postReq.getPath());
        assertTrue(postReq.getBody().readUtf8().contains("\"audioKey\":\"g:12\""));
        assertEquals(2, postResp.body().getData().getPlayCount());
        assertEquals(2, postResp.body().getData().getMaxPlays());
        assertEquals("https://cdn.vsatcompass.vn/audio/12.mp3", postResp.body().getData().getAudioUrl());
    }

    private void enqueueData(String dataJson) {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"data\":" + dataJson + "}"));
    }

    private void assertReturnTypeContains(
            String methodName,
            String expected,
            Class<?>... parameterTypes
    ) throws Exception {
        Method method = ExamApi.class.getMethod(methodName, parameterTypes);
        assertTrue(method.getGenericReturnType().getTypeName().contains("ApiResponse"));
        assertTrue(method.getGenericReturnType().getTypeName().contains(expected));
    }

    private String questionJson() {
        return "{"
                + "\"id\":4,"
                + "\"questionCode\":\"Q-CONTENT-4\","
                + "\"content\":\"What is 2 + 2?\","
                + "\"questionType\":\"SINGLE_CHOICE\","
                + "\"difficulty\":\"EASY\","
                + "\"order\":1,"
                + "\"options\":[{\"id\":10,\"content\":\"4\",\"order\":1}]"
                + "}";
    }

    private String answerKeysJson() {
        return "{"
                + "\"sessionId\":7,"
                + "\"examId\":6,"
                + "\"questions\":[{\"questionId\":4,\"correctOptionIds\":[10],"
                + "\"explanation\":\"Basic addition\"}]"
                + "}";
    }
}
