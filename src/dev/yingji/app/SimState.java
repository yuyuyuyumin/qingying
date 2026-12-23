package dev.yingji.app;

import java.util.concurrent.CopyOnWriteArrayList;

/** 进程内共享的模拟状态。仅主线程写入，界面通过监听器刷新。 */
public final class SimState {
    private SimState() {}

    public enum Mode { IDLE, LOCATION, ROUTE, JOYSTICK }

    public interface Listener {
        void onSimChanged();
    }

    public static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    public static volatile Mode mode = Mode.IDLE;

    /** 当前模拟位置（WGS-84）。 */
    public static volatile double lat = Double.NaN;
    public static volatile double lng = Double.NaN;
    public static volatile float bearing = 0f;
    public static volatile float speed = 0f; // m/s

    /** 设备真实位置：仅在本机地图上显示，不存储、不上传。 */
    public static volatile double realLat = Double.NaN;
    public static volatile double realLng = Double.NaN;
    public static volatile boolean hasReal = false;
    /** 真实定位精度（米）与定位时间（毫秒），用于过滤基站粗定位、保留更准的 GPS/融合结果。 */
    public static volatile float realAccuracy = 0f;
    public static volatile long realFixTime = 0L;
    /** 本次模拟开始时，是否让系统 fused 源保持真实（供「同时显示原始位置」使用）。 */
    public static volatile boolean realFusedAvailable = false;

    /** 路线回放进度。 */
    public static volatile String routeId = null;
    public static volatile String routeName = null;
    public static volatile double routeTravelled = 0;
    public static volatile double routeTotal = 0;
    public static volatile boolean routePaused = false;
    public static volatile boolean routeBackward = false;
    public static volatile String routePlayMode = "once";
    public static volatile String routeSpeedMode = "walk";

    public static volatile long elapsedMs = 0;
    public static volatile String error = null;

    /** 启动路线前由界面写入，服务读取后清空。 */
    public static volatile Route pendingRoute = null;

    public static void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    public static void notifyChanged() {
        for (Listener l : listeners) l.onSimChanged();
    }

    public static boolean isRunning() {
        return mode != Mode.IDLE;
    }

    public static boolean hasSimPos() {
        return !Double.isNaN(lat) && !Double.isNaN(lng);
    }

    public static boolean isRouteRunning(String id) {
        return mode == Mode.ROUTE && routeId != null && routeId.equals(id);
    }
}
