package com.example.v_sat_compass.data.model.session;

import com.google.gson.annotations.SerializedName;

public class AudioPlayResponse {
    @SerializedName("audioKey")
    private String audioKey;

    @SerializedName("playCount")
    private int playCount;

    @SerializedName("maxPlays")
    private int maxPlays;

    @SerializedName("allowed")
    private boolean allowed;

    @SerializedName(value = "audioUrl", alternate = {"streamUrl"})
    private String audioUrl;

    @SerializedName("expiresInSeconds")
    private Long expiresInSeconds;

    public String getAudioKey() { return audioKey; }
    public int getPlayCount() { return playCount; }
    public int getMaxPlays() { return maxPlays; }
    public boolean isAllowed() { return allowed; }
    public String getAudioUrl() { return audioUrl; }
    public Long getExpiresInSeconds() { return expiresInSeconds; }
}
