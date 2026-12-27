package com.clockmods.weather;

import com.clockmods.BuildConfig;

public final class QWeatherConfig {
    private QWeatherConfig() { }
    public static boolean isConfigured() {
        return isApiHost(BuildConfig.QWEATHER_API_HOST)
                && notBlank(BuildConfig.QWEATHER_CREDENTIAL_ID)
                && notBlank(BuildConfig.QWEATHER_DEVELOPER_ID)
                && notBlank(BuildConfig.QWEATHER_PROJECT_ID)
                && notBlank(BuildConfig.QWEATHER_PRIVATE_KEY_BASE64)
                && !BuildConfig.QWEATHER_CREDENTIAL_ID.startsWith("replace-")
                && !BuildConfig.QWEATHER_DEVELOPER_ID.startsWith("replace-");
    }
    static boolean isApiHost(String value) {
        return value != null && value.length() <= 253
                && value.matches("(?i)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+qweatherapi\\.com");
    }

    public static String apiHost() { return BuildConfig.QWEATHER_API_HOST; }
    public static String credentialId() { return BuildConfig.QWEATHER_CREDENTIAL_ID; }
    public static String developerId() { return BuildConfig.QWEATHER_DEVELOPER_ID; }
    public static String projectId() { return BuildConfig.QWEATHER_PROJECT_ID; }
    public static String privateKeyBase64() { return BuildConfig.QWEATHER_PRIVATE_KEY_BASE64; }
    private static boolean notBlank(String value) { return value != null && value.trim().length() > 0; }
}
