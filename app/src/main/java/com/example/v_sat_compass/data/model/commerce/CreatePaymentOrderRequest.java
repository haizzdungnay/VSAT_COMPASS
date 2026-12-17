package com.example.v_sat_compass.data.model.commerce;

import com.google.gson.annotations.SerializedName;

public class CreatePaymentOrderRequest {
    @SerializedName("examId")
    private Long examId;

    @SerializedName("packageId")
    private Long packageId;

    public CreatePaymentOrderRequest() {}

    public CreatePaymentOrderRequest(Long examId, Long packageId) {
        this.examId = examId;
        this.packageId = packageId;
    }

    public static CreatePaymentOrderRequest forExam(long examId) {
        return new CreatePaymentOrderRequest(examId, null);
    }

    public static CreatePaymentOrderRequest forPackage(long packageId) {
        return new CreatePaymentOrderRequest(null, packageId);
    }

    public Long getExamId() { return examId; }
    public Long getPackageId() { return packageId; }
}
