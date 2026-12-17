package com.example.v_sat_compass.util;

import com.google.gson.Gson;

/**
 * Thread-safe shared {@link Gson} singleton to avoid redundant allocations across repositories and UI.
 */
public final class SharedGson {

    private static final Gson INSTANCE = new Gson();

    private SharedGson() {}

    public static Gson get() {
        return INSTANCE;
    }
}
