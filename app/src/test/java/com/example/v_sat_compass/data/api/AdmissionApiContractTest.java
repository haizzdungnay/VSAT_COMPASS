package com.example.v_sat_compass.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.model.admission.AdmissionPredictionResponse;
import com.example.v_sat_compass.data.model.admission.UniversityResponse;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class AdmissionApiContractTest {

    private MockWebServer server;
    private AdmissionApi admissionApi;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(server.url("/api/v1/"))
                .client(new OkHttpClient.Builder().build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        admissionApi = retrofit.create(AdmissionApi.class);
    }

    @After
    public void tearDown() throws IOException {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void getUniversities_parsesUniversityList() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":["
                        + "{\"id\":1,\"code\":\"HUB\",\"name\":\"ĐH Ngân hàng TP.HCM\",\"region\":\"MIEN_NAM\"},"
                        + "{\"id\":2,\"code\":\"CTU\",\"name\":\"ĐH Cần Thơ\",\"region\":\"MIEN_TAY\"}"
                        + "]}"));

        Response<ApiResponse<List<UniversityResponse>>> resp = admissionApi.getUniversities().execute();
        RecordedRequest req = server.takeRequest();

        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/admissions/universities", req.getPath());
        assertTrue(resp.isSuccessful());
        assertNotNull(resp.body());
        assertTrue(resp.body().isSuccess());
        assertEquals(2, resp.body().getData().size());
        assertEquals("HUB", resp.body().getData().get(0).getCode());
        assertEquals("CTU", resp.body().getData().get(1).getCode());
    }

    @Test
    public void getSubjectCombos_parsesComboList() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":[\"A00\",\"A01\",\"D01\"]}"));

        Response<ApiResponse<List<String>>> resp = admissionApi.getSubjectCombos().execute();
        RecordedRequest req = server.takeRequest();

        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/admissions/subject-combos", req.getPath());
        assertTrue(resp.isSuccessful());
        assertNotNull(resp.body());
        assertEquals(3, resp.body().getData().size());
        assertEquals("A00", resp.body().getData().get(0));
    }

    @Test
    public void predict_postsTotalScoreAndParsesPredictions() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"success\":true,\"data\":{"
                        + "\"totalScore\":315.0,\"subjectCombo\":\"A00\",\"year\":2026,"
                        + "\"safeCount\":1,\"fitCount\":1,\"riskCount\":0,\"totalEvaluated\":2,"
                        + "\"predictions\":[{"
                        + "\"benchmarkId\":10,\"universityId\":1,\"universityCode\":\"HUB\","
                        + "\"universityName\":\"ĐH Ngân hàng TP.HCM\",\"region\":\"MIEN_NAM\","
                        + "\"majorCode\":\"7340201\",\"majorName\":\"Tài chính - Ngân hàng\","
                        + "\"subjectCombo\":\"A00\",\"year\":2026,\"cutoffScore\":285.0,"
                        + "\"delta\":30.0,\"classification\":\"SAFE\",\"notes\":\"Chuẩn 2026\""
                        + "}]}}"));

        Map<String, Object> body = new HashMap<>();
        body.put("totalScore", 315.0);
        body.put("subjectCombo", "A00");

        Response<ApiResponse<AdmissionPredictionResponse>> resp = admissionApi.predict(body).execute();
        RecordedRequest req = server.takeRequest();

        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/admissions/predict", req.getPath());
        String sentBody = req.getBody().readUtf8();
        assertTrue(sentBody.contains("\"totalScore\":315.0"));
        assertTrue(sentBody.contains("\"subjectCombo\":\"A00\""));

        assertTrue(resp.isSuccessful());
        assertNotNull(resp.body());
        AdmissionPredictionResponse data = resp.body().getData();
        assertNotNull(data);
        assertEquals(1, data.getSafeCount());
        assertEquals(1, data.getPredictions().size());
        assertEquals("HUB", data.getPredictions().get(0).getUniversityCode());
        assertEquals("SAFE", data.getPredictions().get(0).getClassification());
        assertEquals(Double.valueOf(285.0), data.getPredictions().get(0).getCutoffScore());
    }
}
