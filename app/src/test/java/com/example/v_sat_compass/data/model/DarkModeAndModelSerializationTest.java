package com.example.v_sat_compass.data.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.model.session.QuestionOptionContentResponse;
import com.example.v_sat_compass.data.model.session.SessionQuestionContentResponse;
import com.example.v_sat_compass.util.AvatarLoader;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import org.junit.After;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

public class DarkModeAndModelSerializationTest {

    private final Gson gson = new Gson();

    @After
    public void tearDown() {
        ApiClient.setBaseUrlOverrideForTest(null);
    }

    @Test
    public void userProfile_deserializesAllFieldsAndEveryFieldHasSerializedName() {
        String json = "{"
                + "\"id\":42,"
                + "\"email\":\"student@vsat.vn\","
                + "\"fullName\":\"Nguyễn Văn A\","
                + "\"phone\":\"0901234567\","
                + "\"gender\":\"MALE\","
                + "\"dateOfBirth\":\"2008-05-12\","
                + "\"role\":\"STUDENT\","
                + "\"status\":\"ACTIVE\","
                + "\"avatarUrl\":\"/api/v1/media/avatars/42.png\","
                + "\"emailVerified\":true,"
                + "\"leaderboardOptIn\":true,"
                + "\"hasGoogleLinked\":true"
                + "}";
        UserProfile profile = gson.fromJson(json, UserProfile.class);

        assertEquals(Long.valueOf(42L), profile.getId());
        assertEquals("student@vsat.vn", profile.getEmail());
        assertEquals("Nguyễn Văn A", profile.getFullName());
        assertEquals("0901234567", profile.getPhone());
        assertEquals("MALE", profile.getGender());
        assertEquals("2008-05-12", profile.getDateOfBirth());
        assertEquals("STUDENT", profile.getRole());
        assertEquals("ACTIVE", profile.getStatus());
        assertEquals("/api/v1/media/avatars/42.png", profile.getAvatarUrl());
        assertTrue(profile.isEmailVerified());
        assertEquals(Boolean.TRUE, profile.getLeaderboardOptIn());
        assertEquals(Boolean.TRUE, profile.getHasGoogleLinked());

        for (Field field : UserProfile.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            assertNotNull(
                    "UserProfile field '" + field.getName() + "' must have @SerializedName for R8 safety",
                    field.getAnnotation(SerializedName.class));
        }
    }

    @Test
    public void publicExamSummaryAndDetail_deserializePriceHasAccessAndExamMode() {
        String json = "{"
                + "\"id\":99,"
                + "\"title\":\"Đề thi thử Quốc gia\","
                + "\"examCode\":\"VSAT-PRO-99\","
                + "\"subjectId\":1,"
                + "\"questionCount\":50,"
                + "\"durationMinutes\":90,"
                + "\"pricingType\":\"PAID\","
                + "\"price\":50000.00,"
                + "\"hasAccess\":false,"
                + "\"examMode\":\"SCHEDULED_MOCK\","
                + "\"difficulty\":\"HARD\""
                + "}";

        PublicExamSummaryResponse summary = gson.fromJson(json, PublicExamSummaryResponse.class);
        assertEquals(Long.valueOf(50000L), summary.getPrice());
        assertEquals(Boolean.FALSE, summary.getHasAccess());
        assertEquals("SCHEDULED_MOCK", summary.getExamMode());

        PublicExamDetailResponse detail = gson.fromJson(json, PublicExamDetailResponse.class);
        assertEquals(Long.valueOf(50000L), detail.getPrice());
        assertEquals(Boolean.FALSE, detail.getHasAccess());
        assertEquals("SCHEDULED_MOCK", detail.getExamMode());

        Exam lockedExam = gson.fromJson(
                "{\"id\":99,\"pricing_type\":\"PAID\",\"price\":50000,\"has_access\":false,\"exam_mode\":\"SCHEDULED_MOCK\"}",
                Exam.class);
        assertFalse(lockedExam.isFree());
        assertFalse(lockedExam.isAccessible());
        assertEquals(Long.valueOf(50000L), lockedExam.getPrice());
        assertEquals("SCHEDULED_MOCK", lockedExam.getExamMode());
        assertEquals("50.000đ", Exam.formatVnd(lockedExam.getPrice()));

        lockedExam.setHasAccess(true);
        assertTrue(lockedExam.isAccessible());
    }

    @Test
    public void sessionQuestionAndOption_deserializeImageUrlAndResolveRelativeMedia() {
        String json = "{"
                + "\"id\":77,"
                + "\"questionCode\":\"Q-IMG-77\","
                + "\"content\":\"Quan sát đồ thị sau:\","
                + "\"imageUrl\":\"/api/v1/media/questions/q77.png\","
                + "\"questionType\":\"SINGLE_CHOICE\","
                + "\"order\":3,"
                + "\"options\":[{"
                + "  \"id\":771,\"content\":\"Hình A\",\"imageUrl\":\"/api/v1/media/options/o771.png\",\"order\":1"
                + "}]"
                + "}";
        SessionQuestionContentResponse q = gson.fromJson(json, SessionQuestionContentResponse.class);
        assertEquals("/api/v1/media/questions/q77.png", q.getImageUrl());
        assertEquals(1, q.getOptions().size());
        QuestionOptionContentResponse opt = q.getOptions().get(0);
        assertEquals("/api/v1/media/options/o771.png", opt.getImageUrl());

        ApiClient.setBaseUrlOverrideForTest("https://api.vsatcompass.vn/api/v1/");
        assertEquals("https://api.vsatcompass.vn/api/v1/media/questions/q77.png",
                AvatarLoader.resolveUrl(q.getImageUrl()));
        assertEquals("https://cdn.vsatcompass.vn/img.png",
                AvatarLoader.resolveUrl("https://cdn.vsatcompass.vn/img.png"));
    }
}
