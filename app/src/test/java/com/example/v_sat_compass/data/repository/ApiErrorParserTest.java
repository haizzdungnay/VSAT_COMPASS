package com.example.v_sat_compass.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.v_sat_compass.data.model.ApiResponse;
import com.example.v_sat_compass.data.repository.ApiErrorParser.ParsedApiError;
import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.lang.reflect.Type;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Response;

public class ApiErrorParserTest {

    private static final MediaType JSON_TYPE = MediaType.get("application/json; charset=utf-8");
    private static final MediaType HTML_TYPE = MediaType.get("text/html; charset=utf-8");
    private static final String FALLBACK = "Có lỗi xảy ra, vui lòng thử lại";

    @Test
    public void parseJson_nestedErrorObject_extractsCodeAndMessage() {
        String raw = "{\"error\":{\"code\":\"CONFLICT\",\"message\":\"Trùng lặp\"}}";
        ParsedApiError parsed = ApiErrorParser.parseJson(409, raw, FALLBACK);

        assertEquals(409, parsed.getStatusCode());
        assertEquals("CONFLICT", parsed.getCode());
        assertEquals("Trùng lặp", parsed.getMessage());
        assertTrue(parsed.isHttpError());
        assertFalse(parsed.isServerError());
    }

    @Test
    public void parseJson_topLevelEnvelope_extractsCodeAndMessage() {
        String raw = "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Bad Request\"}";
        ParsedApiError parsed = ApiErrorParser.parseJson(400, raw, FALLBACK);

        assertEquals(400, parsed.getStatusCode());
        assertEquals("INVALID_REQUEST", parsed.getCode());
        assertEquals("Bad Request", parsed.getMessage());
        assertTrue(parsed.isHttpError());
        assertFalse(parsed.isServerError());
    }

    @Test
    public void parseJson_nestedFieldsTakePrecedenceWithTopLevelFallback() {
        String nestedWins = "{\"code\":\"ROOT_CODE\",\"message\":\"Root msg\","
                + "\"error\":{\"code\":\"NESTED_CODE\",\"message\":\"Nested msg\"}}";
        ParsedApiError first = ApiErrorParser.parseJson(422, nestedWins, FALLBACK);
        assertEquals("NESTED_CODE", first.getCode());
        assertEquals("Nested msg", first.getMessage());

        String hybrid = "{\"message\":\"Top level msg\",\"error\":{\"code\":\"ONLY_CODE\"}}";
        ParsedApiError second = ApiErrorParser.parseJson(422, hybrid, FALLBACK);
        assertEquals("ONLY_CODE", second.getCode());
        assertEquals("Top level msg", second.getMessage());
    }

    @Test
    public void parseJson_html502GatewayBody_returnsCleanFallbackNeverLeaksHtml() {
        String html = "<!DOCTYPE html><html><head><title>502 Bad Gateway</title></head>"
                + "<body><h1>502 Bad Gateway</h1><hr>nginx</body></html>";
        ParsedApiError parsed = ApiErrorParser.parseJson(502, html, FALLBACK);

        assertEquals(502, parsed.getStatusCode());
        assertNull(parsed.getCode());
        assertEquals(FALLBACK, parsed.getMessage());
        assertFalse(parsed.getMessage().contains("<html"));
        assertFalse(parsed.getMessage().contains("nginx"));
        assertTrue(parsed.isServerError());
        assertFalse(parsed.isHttpError());
    }

    @Test
    public void parseJson_malformedJsonOrRawText_neverLeaksRawBody() {
        ParsedApiError malformed = ApiErrorParser.parseJson(500, "{\"error\": broken", FALLBACK);
        assertNull(malformed.getCode());
        assertEquals(FALLBACK, malformed.getMessage());
        assertTrue(malformed.isServerError());

        ParsedApiError plain = ApiErrorParser.parseJson(503, "Service Unavailable raw stacktrace", FALLBACK);
        assertNull(plain.getCode());
        assertEquals(FALLBACK, plain.getMessage());
        assertFalse(plain.getMessage().contains("stacktrace"));
    }

    @Test
    public void parseJson_nonObjectJson_returnsCleanFallback() {
        ParsedApiError arrayBody = ApiErrorParser.parseJson(400, "[\"err1\",\"err2\"]", FALLBACK);
        assertNull(arrayBody.getCode());
        assertEquals(FALLBACK, arrayBody.getMessage());

        ParsedApiError primitiveBody = ApiErrorParser.parseJson(400, "\"raw string\"", FALLBACK);
        assertNull(primitiveBody.getCode());
        assertEquals(FALLBACK, primitiveBody.getMessage());
    }

    @Test
    public void parseJson_blankOrNullJsonAndBlankFields_fallsBackCleanly() {
        ParsedApiError nullJson = ApiErrorParser.parseJson(404, null, FALLBACK);
        assertNull(nullJson.getCode());
        assertEquals(FALLBACK, nullJson.getMessage());

        ParsedApiError blankFields = ApiErrorParser.parseJson(
                400, "{\"error\":{\"code\":\"   \",\"message\":\"   \"}}", FALLBACK);
        assertNull(blankFields.getCode());
        assertEquals(FALLBACK, blankFields.getMessage());
    }

    @Test
    public void parseJson_classifies4xxVs5xxAndNonErrorCodes() {
        ParsedApiError err400 = ApiErrorParser.parseJson(400, null, FALLBACK);
        assertTrue(err400.isHttpError());
        assertFalse(err400.isServerError());

        ParsedApiError err499 = ApiErrorParser.parseJson(499, null, FALLBACK);
        assertTrue(err499.isHttpError());
        assertFalse(err499.isServerError());

        ParsedApiError err500 = ApiErrorParser.parseJson(500, null, FALLBACK);
        assertTrue(err500.isServerError());
        assertFalse(err500.isHttpError());

        ParsedApiError ok200 = ApiErrorParser.parseJson(200, null, FALLBACK);
        assertFalse(ok200.isHttpError());
        assertFalse(ok200.isServerError());
    }

    @Test
    public void parseResponse_nullResponse_returnsZeroStatusAndFallback() {
        ParsedApiError parsed = ApiErrorParser.parseResponse(null, FALLBACK);
        assertEquals(0, parsed.getStatusCode());
        assertNull(parsed.getCode());
        assertEquals(FALLBACK, parsed.getMessage());
        assertFalse(parsed.isHttpError());
        assertFalse(parsed.isServerError());
    }

    @Test
    public void parseResponse_httpErrorWithJsonErrorBody_parsesNestedError() {
        ResponseBody body = ResponseBody.create(
                "{\"error\":{\"code\":\"CONFLICT\",\"message\":\"Trùng lặp\"}}", JSON_TYPE);
        Response<Object> response = Response.error(409, body);

        ParsedApiError parsed = ApiErrorParser.parseResponse(response, FALLBACK);
        assertEquals(409, parsed.getStatusCode());
        assertEquals("CONFLICT", parsed.getCode());
        assertEquals("Trùng lặp", parsed.getMessage());
        assertTrue(parsed.isHttpError());
    }

    @Test
    public void parseResponse_http502WithHtmlErrorBody_returnsCleanFallback() {
        ResponseBody body = ResponseBody.create("<html><body>502 Bad Gateway</body></html>", HTML_TYPE);
        Response<Object> response = Response.error(502, body);

        ParsedApiError parsed = ApiErrorParser.parseResponse(response, FALLBACK);
        assertEquals(502, parsed.getStatusCode());
        assertNull(parsed.getCode());
        assertEquals(FALLBACK, parsed.getMessage());
        assertTrue(parsed.isServerError());
    }

    @Test
    public void parseResponse_200WithApiResponseErrorBody_extractsBodyError() {
        Type type = new TypeToken<ApiResponse<String>>() {}.getType();
        ApiResponse<String> apiResponse = SharedGson.get().fromJson(
                "{\"error\":{\"code\":\"QUOTA_EXCEEDED\",\"message\":\"Hết lượt hôm nay\"}}", type);
        Response<ApiResponse<String>> response = Response.success(apiResponse);

        ParsedApiError parsed = ApiErrorParser.parseResponse(response, FALLBACK);
        assertEquals(200, parsed.getStatusCode());
        assertEquals("QUOTA_EXCEEDED", parsed.getCode());
        assertEquals("Hết lượt hôm nay", parsed.getMessage());
    }

    @Test
    public void parseBodyError_handlesErrorInfoTopLevelMessageAndNullBody() {
        Type type = new TypeToken<ApiResponse<String>>() {}.getType();
        ApiResponse<String> topOnly = SharedGson.get().fromJson(
                "{\"message\":\"  Cập nhật thất bại  \"}", type);
        ParsedApiError parsedTop = ApiErrorParser.parseBodyError(topOnly, 400, FALLBACK);
        assertNull(parsedTop.getCode());
        assertEquals("Cập nhật thất bại", parsedTop.getMessage());
        assertTrue(parsedTop.isHttpError());

        ParsedApiError parsedNull = ApiErrorParser.parseBodyError(null, 500, FALLBACK);
        assertNull(parsedNull.getCode());
        assertEquals(FALLBACK, parsedNull.getMessage());
        assertTrue(parsedNull.isServerError());
    }

    @Test
    public void extractMessage_andExtractMessageWithStatus_fallbackBehavior() {
        Response<Object> withMsg = Response.error(
                400, ResponseBody.create("{\"message\":\"Email không hợp lệ\"}", JSON_TYPE));
        assertEquals("Email không hợp lệ", ApiErrorParser.extractMessage(withMsg, FALLBACK));

        Response<Object> withMsg2 = Response.error(
                400, ResponseBody.create("{\"message\":\"Email không hợp lệ\"}", JSON_TYPE));
        assertEquals("Email không hợp lệ", ApiErrorParser.extractMessageWithStatus(withMsg2, FALLBACK));

        Response<Object> empty404 = Response.error(404, ResponseBody.create("", JSON_TYPE));
        assertEquals(FALLBACK, ApiErrorParser.extractMessage(empty404, FALLBACK));

        Response<Object> html503 = Response.error(503, ResponseBody.create("<html>down</html>", HTML_TYPE));
        assertEquals(FALLBACK + " (HTTP 503)", ApiErrorParser.extractMessageWithStatus(html503, FALLBACK));

        assertEquals(FALLBACK + " (HTTP 0)", ApiErrorParser.extractMessageWithStatus(null, FALLBACK));
    }

    @Test
    public void safeNetworkMessage_returnsTrimmedThrowableMessageOrFallback() {
        assertEquals("timeout", ApiErrorParser.safeNetworkMessage(new RuntimeException("  timeout  "), FALLBACK));
        assertEquals(FALLBACK, ApiErrorParser.safeNetworkMessage(new RuntimeException("   "), FALLBACK));
        assertEquals(FALLBACK, ApiErrorParser.safeNetworkMessage(new RuntimeException((String) null), FALLBACK));
        assertEquals(FALLBACK, ApiErrorParser.safeNetworkMessage(null, FALLBACK));
    }
}
