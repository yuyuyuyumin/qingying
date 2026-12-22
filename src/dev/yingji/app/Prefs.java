package dev.yingji.app;

import android.content.Context;
import android.content.SharedPreferences;

/** 应用设置（SharedPreferences 封装）。速度统一以 m/s 存储。 */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public static String speedLabel(String mode) {
        if ("run".equals(mode)) return "跑步";
        if ("cycle".equals(mode)) return "骑行";
        return "步行";
    }

    public static float speed(Context c, String mode) {
        float def = "run".equals(mode) ? 3.0f : ("cycle".equals(mode) ? 5.5f : 1.4f);
        return sp(c).getFloat("speed_" + mode, def);
    }

    public static void setSpeed(Context c, String mode, float mps) {
        sp(c).edit().putFloat("speed_" + mode, Math.max(0.1f, Math.min(60f, mps))).apply();
    }

    public static int intervalMs(Context c) {
        return sp(c).getInt("interval_ms", 200);
    }

    public static void setIntervalMs(Context c, int ms) {
        sp(c).edit().putInt("interval_ms", ms).apply();
    }

    public static float altitude(Context c) {
        return sp(c).getFloat("altitude", 50f);
    }

    public static void setAltitude(Context c, float v) {
        sp(c).edit().putFloat("altitude", v).apply();
    }

    public static float accuracy(Context c) {
        return sp(c).getFloat("accuracy", 8f);
    }

    public static void setAccuracy(Context c, float v) {
        sp(c).edit().putFloat("accuracy", Math.max(1f, v)).apply();
    }

    /** "amap" 高德瓦片（默认）或 "osm"。 */
    public static String mapSource(Context c) {
        return sp(c).getString("map_source", "amap");
    }

    public static void setMapSource(Context c, String v) {
        sp(c).edit().putString("map_source", v).apply();
    }

    /** 上报给系统时是否转成 GCJ-02（国内部分应用期望该坐标系）。 */
    public static boolean outputGcj(Context c) {
        return sp(c).getBoolean("output_gcj", false);
    }

    public static void setOutputGcj(Context c, boolean v) {
        sp(c).edit().putBoolean("output_gcj", v).apply();
    }

    /** 开始路线模拟时，是否在其他应用上层显示路线悬浮控制窗。 */
    public static boolean routeOverlay(Context c) {
        return sp(c).getBoolean("route_overlay", true);
    }

    public static void setRouteOverlay(Context c, boolean v) {
        sp(c).edit().putBoolean("route_overlay", v).apply();
    }

    // ---------------- 捐赠记录（仅本机保存，用于感谢反馈，不涉及支付信息） ----------------

    public static int donateAmount(Context c) {
        return sp(c).getInt("donate_amount", 0);
    }

    public static long donateTime(Context c) {
        return sp(c).getLong("donate_time", 0L);
    }

    public static void setDonation(Context c, int amount, long time) {
        sp(c).edit().putInt("donate_amount", amount).putLong("donate_time", time).apply();
    }

    // ---------------- 动态更新 ----------------

    public static int skippedUpdateCode(Context c) {
        return sp(c).getInt("skipped_update", 0);
    }

    public static void setSkippedUpdateCode(Context c, int code) {
        sp(c).edit().putInt("skipped_update", code).apply();
    }

    public static long pendingDownloadId(Context c) {
        return sp(c).getLong("pending_dl", 0L);
    }

    public static void setPendingDownload(Context c, long id) {
        sp(c).edit().putLong("pending_dl", id).apply();
    }

    /** 记录待安装下载：任务 id、候选线路列表（换行分隔）、当前线路下标。 */
    public static void setPendingDownload(Context c, long id, String urls, int index) {
        sp(c).edit().putLong("pending_dl", id).putString("pending_urls", urls)
                .putInt("pending_idx", index).apply();
    }

    public static String pendingDownloadUrls(Context c) {
        return sp(c).getString("pending_urls", "");
    }

    public static int pendingDownloadIndex(Context c) {
        return sp(c).getInt("pending_idx", 0);
    }

    public static void clearPendingDownload(Context c) {
        sp(c).edit().remove("pending_dl").remove("pending_urls").remove("pending_idx").apply();
    }
}
