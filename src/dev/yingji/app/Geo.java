package dev.yingji.app;

import java.util.Locale;

/** 地理与坐标工具：距离、方位、GCJ-02 纠偏、坐标解析与展示格式化。 */
public final class Geo {
    private Geo() {}

    private static final double A = 6378245.0;
    private static final double EE = 0.00669342162296594323;

    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * 6371000.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static float bearing(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dl = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        double deg = Math.toDegrees(Math.atan2(y, x));
        return (float) ((deg + 360.0) % 360.0);
    }

    /** 从给定点沿方位角移动指定距离（米）。 */
    public static double[] offset(double lat, double lng, double distMeters, double bearingDeg) {
        double d = distMeters / 6371000.0;
        double br = Math.toRadians(bearingDeg);
        double p1 = Math.toRadians(lat), l1 = Math.toRadians(lng);
        double p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(br));
        double l2 = l1 + Math.atan2(Math.sin(br) * Math.sin(d) * Math.cos(p1),
                Math.cos(d) - Math.sin(p1) * Math.sin(p2));
        return new double[]{Math.toDegrees(p2), ((Math.toDegrees(l2) + 540.0) % 360.0) - 180.0};
    }

    private static boolean outOfChina(double lat, double lng) {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271;
    }

    private static double tLat(double x, double y) {
        double r = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
        r += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
        r += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0;
        r += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320.0 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0;
        return r;
    }

    private static double tLng(double x, double y) {
        double r = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
        r += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
        r += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0;
        r += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0;
        return r;
    }

    /** WGS-84 → GCJ-02（国测局坐标，高德等国内底图使用）。境外坐标原样返回。 */
    public static double[] wgsToGcj(double lat, double lng) {
        if (outOfChina(lat, lng)) return new double[]{lat, lng};
        double dLat = tLat(lng - 105.0, lat - 35.0);
        double dLng = tLng(lng - 105.0, lat - 35.0);
        double radLat = lat / 180.0 * Math.PI;
        double magic = Math.sin(radLat);
        magic = 1 - EE * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * Math.PI);
        dLng = (dLng * 180.0) / (A / sqrtMagic * Math.cos(radLat) * Math.PI);
        return new double[]{lat + dLat, lng + dLng};
    }

    /** GCJ-02 → WGS-84（迭代逼近）。 */
    public static double[] gcjToWgs(double lat, double lng) {
        if (outOfChina(lat, lng)) return new double[]{lat, lng};
        double wLat = lat, wLng = lng;
        for (int i = 0; i < 6; i++) {
            double[] g = wgsToGcj(wLat, wLng);
            wLat += lat - g[0];
            wLng += lng - g[1];
        }
        return new double[]{wLat, wLng};
    }

    /** GCJ-02 → BD-09（百度坐标偏移）。 */
    public static double[] gcjToBd09(double lat, double lng) {
        double x = lng, y = lat;
        double z = Math.sqrt(x * x + y * y) + 0.00002 * Math.sin(y * Math.PI * 3000.0 / 180.0);
        double theta = Math.atan2(y, x) + 0.000003 * Math.cos(x * Math.PI * 3000.0 / 180.0);
        return new double[]{z * Math.sin(theta) + 0.006, z * Math.cos(theta) + 0.0065};
    }

    /** BD-09 → GCJ-02。 */
    public static double[] bd09ToGcj(double lat, double lng) {
        double x = lng - 0.0065, y = lat - 0.006;
        double z = Math.sqrt(x * x + y * y) - 0.00002 * Math.sin(y * Math.PI * 3000.0 / 180.0);
        double theta = Math.atan2(y, x) - 0.000003 * Math.cos(x * Math.PI * 3000.0 / 180.0);
        return new double[]{z * Math.sin(theta), z * Math.cos(theta)};
    }

    public static double[] wgsToBd09(double lat, double lng) {
        double[] g = wgsToGcj(lat, lng);
        return gcjToBd09(g[0], g[1]);
    }

    public static double[] bd09ToWgs(double lat, double lng) {
        double[] g = bd09ToGcj(lat, lng);
        return gcjToWgs(g[0], g[1]);
    }

    /** 内部 WGS-84 → 指定坐标系（"gcj02" / "bd09" / 其他视为 WGS-84）。 */
    public static double[] fromWgs(double lat, double lng, String sys) {
        if ("gcj02".equals(sys)) return wgsToGcj(lat, lng);
        if ("bd09".equals(sys)) return wgsToBd09(lat, lng);
        return new double[]{lat, lng};
    }

    /** 指定坐标系 → 内部 WGS-84。 */
    public static double[] toWgs(double lat, double lng, String sys) {
        if ("gcj02".equals(sys)) return gcjToWgs(lat, lng);
        if ("bd09".equals(sys)) return bd09ToWgs(lat, lng);
        return new double[]{lat, lng};
    }

    public static String coordSystemName(String sys) {
        if ("gcj02".equals(sys)) return "GCJ-02";
        if ("bd09".equals(sys)) return "BD-09";
        return "WGS-84";
    }

    /** 解析 "纬度, 经度" 坐标；成功返回 {lat, lng}，失败返回 null。支持中文逗号与空格分隔。 */
    public static double[] parseCoordinate(String text) {
        if (text == null) return null;
        String s = text.trim().replace('，', ',').replace('、', ',').replace('；', ',');
        String[] parts = s.split("[,\\s]+");
        if (parts.length != 2) return null;
        try {
            double a = Double.parseDouble(parts[0]);
            double b = Double.parseDouble(parts[1]);
            if (Math.abs(a) <= 90 && Math.abs(b) <= 180) return new double[]{a, b};
            if (Math.abs(a) <= 180 && Math.abs(b) <= 90) return new double[]{b, a};
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    public static String formatCoord(double lat, double lng) {
        return String.format(Locale.US, "%.5f, %.5f", lat, lng);
    }

    public static String formatDistance(double meters) {
        if (meters < 1000) return String.format(Locale.US, "%.0f m", meters);
        if (meters < 10000) return String.format(Locale.US, "%.2f km", meters / 1000.0);
        return String.format(Locale.US, "%.1f km", meters / 1000.0);
    }

    public static String formatDuration(double seconds) {
        if (seconds < 60) return "不到 1 分钟";
        long totalMin = Math.round(seconds / 60.0);
        if (totalMin < 60) return totalMin + " 分钟";
        return (totalMin / 60) + " 小时 " + (totalMin % 60) + " 分钟";
    }

    /** 毫秒 → mm:ss 或 h:mm:ss。 */
    public static String formatClock(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%02d:%02d", m, sec);
    }

    public static String formatSpeedKmh(double mps) {
        return String.format(Locale.US, "%.1f km/h", mps * 3.6);
    }
}
