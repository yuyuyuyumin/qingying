package dev.yingji.app;

import org.json.JSONObject;

/** 一次模拟运行的记录。 */
public class RunRecord {
    public String id;
    public String mode;     // location / route / joystick
    public String title;
    public String detail;
    public double lat;
    public double lng;
    public long durationSec;
    public long time;

    public RunRecord(String id, String mode, String title, String detail, double lat, double lng,
                     long durationSec, long time) {
        this.id = id;
        this.mode = mode;
        this.title = title;
        this.detail = detail;
        this.lat = lat;
        this.lng = lng;
        this.durationSec = durationSec;
        this.time = time;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("mode", mode).put("title", title).put("detail", detail)
                    .put("lat", lat).put("lng", lng).put("durationSec", durationSec).put("time", time);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static RunRecord fromJson(JSONObject o) {
        if (o == null) return null;
        return new RunRecord(o.optString("id", ""), o.optString("mode", "location"),
                o.optString("title", ""), o.optString("detail", ""),
                o.optDouble("lat", 0), o.optDouble("lng", 0), o.optLong("durationSec", 0), o.optLong("time", 0));
    }
}
