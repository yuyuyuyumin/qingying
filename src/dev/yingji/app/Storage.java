package dev.yingji.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 本地数据：收藏地点、路线、模拟记录。全部以 JSON 字符串保存在 SharedPreferences。 */
public final class Storage {
    private Storage() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("data", Context.MODE_PRIVATE);
    }

    public static String newId() {
        return Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
    }

    // ---------------- 收藏地点 ----------------

    private static List<Place> readPlaces(Context c) {
        List<Place> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("favorites", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                Place p = Place.fromJson(arr.optJSONObject(i));
                if (p != null) list.add(p);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static void writePlaces(Context c, List<Place> list) {
        JSONArray arr = new JSONArray();
        for (Place p : list) arr.put(p.toJson());
        sp(c).edit().putString("favorites", arr.toString()).apply();
    }

    public static List<Place> favorites(Context c) {
        return readPlaces(c);
    }

    public static void saveFavorite(Context c, Place p) {
        List<Place> list = readPlaces(c);
        list.removeIf(x -> x.id.equals(p.id));
        list.add(0, p);
        writePlaces(c, list);
    }

    public static void removeFavorite(Context c, String id) {
        List<Place> list = readPlaces(c);
        list.removeIf(x -> x.id.equals(id));
        writePlaces(c, list);
    }

    public static void renameFavorite(Context c, String id, String name) {
        List<Place> list = readPlaces(c);
        for (Place p : list) if (p.id.equals(id)) p.name = name;
        writePlaces(c, list);
    }

    public static boolean isFavorite(Context c, double lat, double lng) {
        for (Place p : readPlaces(c)) {
            if (Geo.distance(p.lat, p.lng, lat, lng) < 4.0) return true;
        }
        return false;
    }

    // ---------------- 路线 ----------------

    private static List<Route> readRoutes(Context c) {
        List<Route> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("routes", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                Route r = Route.fromJson(arr.optJSONObject(i));
                if (r != null) list.add(r);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        return list;
    }

    private static void writeRoutes(Context c, List<Route> list) {
        JSONArray arr = new JSONArray();
        for (Route r : list) arr.put(r.toJson());
        sp(c).edit().putString("routes", arr.toString()).apply();
    }

    public static List<Route> routes(Context c) {
        return readRoutes(c);
    }

    public static Route route(Context c, String id) {
        if (id == null) return null;
        for (Route r : readRoutes(c)) if (r.id.equals(id)) return r;
        return null;
    }

    public static void saveRoute(Context c, Route r) {
        if (r == null) return;
        r.updatedAt = System.currentTimeMillis();
        List<Route> list = readRoutes(c);
        list.removeIf(x -> x.id.equals(r.id));
        list.add(r);
        writeRoutes(c, list);
    }

    public static void removeRoute(Context c, String id) {
        List<Route> list = readRoutes(c);
        list.removeIf(x -> x.id.equals(id));
        writeRoutes(c, list);
    }

    public static Route duplicateRoute(Context c, String id) {
        Route src = route(c, id);
        if (src == null) return null;
        Route copy = src.copy();
        copy.id = newId();
        copy.name = src.name + " 副本";
        saveRoute(c, copy);
        return copy;
    }

    // ---------------- 模拟记录 ----------------

    public static List<RunRecord> history(Context c) {
        List<RunRecord> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("history", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                RunRecord r = RunRecord.fromJson(arr.optJSONObject(i));
                if (r != null) list.add(r);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static void writeHistory(Context c, List<RunRecord> list) {
        JSONArray arr = new JSONArray();
        for (RunRecord r : list) arr.put(r.toJson());
        sp(c).edit().putString("history", arr.toString()).apply();
    }

    public static void addHistory(Context c, RunRecord r) {
        List<RunRecord> list = history(c);
        list.add(0, r);
        while (list.size() > 30) list.remove(list.size() - 1);
        writeHistory(c, list);
    }

    public static void removeHistory(Context c, String id) {
        List<RunRecord> list = history(c);
        list.removeIf(x -> x.id.equals(id));
        writeHistory(c, list);
    }

    public static void clearHistory(Context c) {
        writeHistory(c, new ArrayList<>());
    }
}
