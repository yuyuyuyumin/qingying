package dev.yingji.app;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 地点搜索与逆地理编码（Photon，OSM 数据，WGS-84）。所有回调都在主线程。 */
public final class Net {
    private Net() {}

    public interface Cb<T> {
        void ok(T value);
        void fail(String message);
    }

    public static class SearchResult {
        public String name = "";
        public String address = "";
        public double lat;
        public double lng;
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String UA = "QingyingMockLocation/1.0 (Android)";

    public static void search(String query, Cb<List<SearchResult>> cb) {
        IO.execute(() -> {
            try {
                String url = "https://photon.komoot.io/api/?q=" + URLEncoder.encode(query, "UTF-8")
                        + "&limit=6&lang=default";
                JSONObject root = new JSONObject(get(url));
                JSONArray features = root.optJSONArray("features");
                List<SearchResult> out = new ArrayList<>();
                if (features != null) {
                    for (int i = 0; i < features.length(); i++) {
                        SearchResult r = parseFeature(features.optJSONObject(i));
                        if (r != null) out.add(r);
                    }
                }
                MAIN.post(() -> cb.ok(out));
            } catch (Exception e) {
                String msg = friendly(e);
                MAIN.post(() -> cb.fail(msg));
            }
        });
    }

    public static void reverse(double lat, double lng, Cb<SearchResult> cb) {
        IO.execute(() -> {
            try {
                String url = "https://photon.komoot.io/reverse?lon=" + lng + "&lat=" + lat
                        + "&limit=1&lang=default";
                JSONObject root = new JSONObject(get(url));
                JSONArray features = root.optJSONArray("features");
                SearchResult r = null;
                if (features != null && features.length() > 0) {
                    r = parseFeature(features.optJSONObject(0));
                }
                final SearchResult result = r;
                MAIN.post(() -> cb.ok(result));
            } catch (Exception e) {
                String msg = friendly(e);
                MAIN.post(() -> cb.fail(msg));
            }
        });
    }

    private static SearchResult parseFeature(JSONObject f) {
        if (f == null) return null;
        try {
            JSONObject p = f.optJSONObject("properties");
            JSONObject g = f.optJSONObject("geometry");
            if (g == null) return null;
            JSONArray c = g.optJSONArray("coordinates");
            if (c == null || c.length() < 2) return null;
            SearchResult r = new SearchResult();
            r.lng = c.optDouble(0);
            r.lat = c.optDouble(1);
            if (p == null) {
                r.name = Geo.formatCoord(r.lat, r.lng);
                r.address = "";
                return r;
            }
            String name = p.optString("name", "");
            String street = p.optString("street", "");
            String house = p.optString("housenumber", "");
            if (name.isEmpty()) {
                if (!street.isEmpty()) name = street + (house.isEmpty() ? "" : house + "号");
                else if (!p.optString("district", "").isEmpty()) name = p.optString("district");
                else if (!p.optString("city", "").isEmpty()) name = p.optString("city");
                else name = Geo.formatCoord(r.lat, r.lng);
            }
            LinkedHashSet<String> parts = new LinkedHashSet<>();
            addPart(parts, p.optString("state", ""));
            addPart(parts, p.optString("city", ""));
            addPart(parts, p.optString("district", ""));
            String road = street.isEmpty() ? "" : (house.isEmpty() ? street : street + house + "号");
            addPart(parts, road);
            r.name = name;
            r.address = String.join(" · ", parts);
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    private static void addPart(LinkedHashSet<String> set, String v) {
        if (v != null && !v.isEmpty() && !set.contains(v)) set.add(v);
    }

    private static String get(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            try (InputStream in = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String friendly(Exception e) {
        if (e instanceof IllegalStateException) return "地点服务暂时不可用（" + e.getMessage() + "）";
        if (e instanceof java.net.SocketTimeoutException) return "地点服务超时，请检查网络后重试";
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException) {
            return "网络不可用，请检查连接后重试";
        }
        if (e instanceof org.json.JSONException) return "地点服务返回数据异常，请稍后重试";
        return "地点服务请求失败，请稍后重试";
    }
}
