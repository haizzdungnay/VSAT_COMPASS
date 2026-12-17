package com.example.v_sat_compass.data.model.session;

import com.google.gson.annotations.SerializedName;

public class QuestionOptionContentResponse {
    @SerializedName("id")
    private long id;

    @SerializedName("content")
    private String content;

    @SerializedName("imageUrl")
    private String imageUrl;

    @SerializedName("order")
    private int order;

    public long getId() { return id; }
    public String getContent() { return content; }
    public String getImageUrl() { return imageUrl; }
    public int getOrder() { return order; }
}
