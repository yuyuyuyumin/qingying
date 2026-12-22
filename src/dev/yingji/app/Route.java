package dev.yingji.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 一条可编辑、可回放的路线。 */
public class Route {
    public String id;
    public String name;
    public final List<Place> points = new ArrayList<>();
    public String speedMode = "walk";   // walk / run / cycle
    public String playMode = "once";    // once / loop / roundtrip
    public long updatedAt;

    public Route(String id, String name) {
        this.id = id;
        this.name = name;
        this.updatedAt = System.currentTimeMillis();
    }

    public double distance() {
        double d = 0;
        for (int i = 1; i < points.size(); i++) {
            Place a = points.get(i - 1), b = points.get(i);
            d += Geo.distance(a.lat, a.lng, b.lat, b.lng);
        }
        return d;
    }

    public double durationSec(android.content.Context c) {
        return distance() / Math.max(0.1f, Prefs.speed(c, speedMode));
    }

    public static String playLabel(String mode) {
        if ("loop".equals(mode)) return "循环";
        if ("roundtrip".equals(mode)) return "往返";
        return "单次";
    }

    public Route copy() {
        Route r = new Route(id, name);
        r.speedMode = speedMode;
        r.playMode = playMode;
        r.updatedAt = updatedAt;
        for (Place p : points) r.points.add(p.copy());
        return r;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("name", name).put("speedMode", speedMode).put("playMode", playMode)
                    .put("updatedAt", updatedAt);
            JSONArray arr = new JSONArray();
            for (Place p : points) arr.put(p.toJson());
            o.put("points", arr);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Route fromJson(JSONObject o) {
        if (o == null) return null;
        Route r = new Route(o.optString("id", ""), o.optString("name", ""));
        r.speedMode = o.optString("speedMode", "walk");
        r.playMode = o.optString("playMode", "once");
        r.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
        JSONArray arr = o.optJSONArray("points");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                Place p = Place.fromJson(arr.optJSONObject(i));
                if (p != null) r.points.add(p);
            }
        }
        return r;
    }
}
