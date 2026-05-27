package com.skygrass.lightskiff.core.manager;

import okhttp3.OkHttpClient;

import java.util.concurrent.TimeUnit;

public class HttpClientManager {
    private final OkHttpClient okHttpClient;

    public HttpClientManager() {
        this.okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build();
    }

    public OkHttpClient getOkHttpClient() {
        return okHttpClient;
    }
}