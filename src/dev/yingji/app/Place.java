package dev.yingji.app;

import org.json.JSONObject;

/** 地点 / 收藏项。坐标始终为 WGS-84。 */
public class Place {
    public String id;
    public String name;
    public String address;
    public double lat;
    public double lng;

    public Place(String id, String name, String address, double lat, double lng) {
        this.id = id;
        this.name = name == null ? "" : name;
        this.address = address == null ? "" : address;
        this.lat = lat;
        this.lng = lng;
    }

    public Place copy() {
        return new Place(id, name, address, lat, lng);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("name", name).put("address", address).put("lat", lat).put("lng", lng);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Place fromJson(JSONObject o) {
        if (o == null) return null;
        return new Place(o.optString("id", ""), o.optString("name", ""), o.optString("address", ""),
                o.optDouble("lat", 0), o.optDouble("lng", 0));
    }
}
