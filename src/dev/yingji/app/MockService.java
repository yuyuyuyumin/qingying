package dev.yingji.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 模拟定位前台服务：接管系统 GPS / 网络定位测试源，支持定点、路线回放（单次 / 循环 / 往返）与摇杆移动。
 * 所有状态写在 {@link SimState} 中，界面只读。
 */
public class MockService extends Service {
    public static final String ACTION_START_LOC = "dev.yingji.app.action.START_LOC";
    public static final String ACTION_START_ROUTE = "dev.yingji.app.action.START_ROUTE";
    public static final String ACTION_START_JOY = "dev.yingji.app.action.START_JOY";
    public static final String ACTION_STOP = "dev.yingji.app.action.STOP";
    public static final String ACTION_PAUSE = "dev.yingji.app.action.PAUSE";
    public static final String ACTION_RESUME = "dev.yingji.app.action.RESUME";

    private static final String EXTRA_LAT = "lat";
    private static final String EXTRA_LNG = "lng";
    private static final String CHANNEL_ID = "simulation";
    private static final int NOTIF_ID = 1101;
    private static final double DEFAULT_LAT = 39.90872;
    private static final double DEFAULT_LNG = 116.39745;

    private static volatile float joyMagnitude = 0f;
    private static volatile float joyBearing = 0f;
    private static volatile MockService instance = null;

    private LocationManager lm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> providers = new ArrayList<>();
    private boolean providersReady = false;
    private boolean fgOk = false;
    private boolean ticking = false;
    private boolean paused = false;

    private double curLat = DEFAULT_LAT, curLng = DEFAULT_LNG;
    private float curBearing = 0f, curSpeed = 0f;

    private Route route;
    private double travelled = 0;
    private boolean routeBackward = false;
    private long elapsedMs = 0;
    private long lastTick = 0;
    private long lastNotif = 0;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
        }
    };

    // ---------------- 对外静态入口 ----------------

    public static void startLocation(Context c, double lat, double lng) {
        Intent i = new Intent(c, MockService.class).setAction(ACTION_START_LOC)
                .putExtra(EXTRA_LAT, lat).putExtra(EXTRA_LNG, lng);
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            Ui.toast(c, "无法启动模拟服务：" + e.getClass().getSimpleName());
        }
    }

    public static void startRoute(Context c, Route r) {
        SimState.pendingRoute = r;
        Intent i = new Intent(c, MockService.class).setAction(ACTION_START_ROUTE);
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            SimState.pendingRoute = null;
            Ui.toast(c, "无法启动路线模拟：" + e.getClass().getSimpleName());
        }
    }

    public static void startJoystick(Context c) {
        Intent i = new Intent(c, MockService.class).setAction(ACTION_START_JOY);
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            Ui.toast(c, "无法启动摇杆：" + e.getClass().getSimpleName());
        }
    }

    public static void pause(Context c) {
        c.startService(new Intent(c, MockService.class).setAction(ACTION_PAUSE));
    }

    public static void resume(Context c) {
        c.startService(new Intent(c, MockService.class).setAction(ACTION_RESUME));
    }

    public static void stop(Context c) {
        // stopService 直接触发 onDestroy，由其在主线程补记历史、恢复状态并隐藏摇杆
        c.stopService(new Intent(c, MockService.class));
    }

    /** 路线悬浮窗：运行时切换速度模式（walk / run / cycle），立即生效并写回已保存的路线。 */
    public static void setRouteSpeedMode(String mode) {
        MockService s = instance;
        if (s == null || SimState.mode != SimState.Mode.ROUTE) return;
        s.handler.post(() -> s.changeSpeedMode(mode));
    }

    /** 路线悬浮窗：运行时切换播放方式（once / loop / roundtrip），立即生效并写回已保存的路线。 */
    public static void setRoutePlayMode(String mode) {
        MockService s = instance;
        if (s == null || SimState.mode != SimState.Mode.ROUTE) return;
        s.handler.post(() -> s.changePlayMode(mode));
    }

    private void changeSpeedMode(String mode) {
        if (route == null || SimState.mode != SimState.Mode.ROUTE) return;
        if (!"run".equals(mode) && !"cycle".equals(mode)) mode = "walk";
        route.speedMode = mode;
        SimState.routeSpeedMode = mode;
        curSpeed = Prefs.speed(this, mode);
        Route saved = Storage.route(this, route.id);
        if (saved != null && !mode.equals(saved.speedMode)) {
            saved.speedMode = mode;
            Storage.saveRoute(this, saved);
        }
        updateNotification();
        SimState.notifyChanged();
    }

    private void changePlayMode(String mode) {
        if (route == null || SimState.mode != SimState.Mode.ROUTE) return;
        if (!"loop".equals(mode) && !"roundtrip".equals(mode)) mode = "once";
        route.playMode = mode;
        routeBackward = false;
        SimState.routePlayMode = mode;
        SimState.routeBackward = false;
        Route saved = Storage.route(this, route.id);
        if (saved != null && !mode.equals(saved.playMode)) {
            saved.playMode = mode;
            Storage.saveRoute(this, saved);
        }
        updateNotification();
        SimState.notifyChanged();
    }

    /** 由悬浮摇杆写入：magnitude 0..1，bearing 0..360（正北为 0，顺时针）。 */
    public static void joyInput(float magnitude, float bearing) {
        joyMagnitude = Math.max(0f, Math.min(1f, magnitude));
        joyBearing = bearing;
    }

    // ---------------- 生命周期 ----------------

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        createChannel();
        Notification n = buildNotification("正在准备位置模拟", "点击通知可返回应用");
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIF_ID, n);
            }
            fgOk = true;
        } catch (Throwable t) {
            fgOk = false;
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!fgOk) {
            return START_NOT_STICKY;
        }
        String action = intent == null ? null : intent.getAction();
        if (action == null) {
            finish(false);
            return START_NOT_STICKY;
        }
        switch (action) {
            case ACTION_START_LOC:
                handleStartLocation(intent.getDoubleExtra(EXTRA_LAT, DEFAULT_LAT),
                        intent.getDoubleExtra(EXTRA_LNG, DEFAULT_LNG));
                break;
            case ACTION_START_ROUTE:
                handleStartRoute();
                break;
            case ACTION_START_JOY:
                handleStartJoystick();
                break;
            case ACTION_PAUSE:
                if (SimState.mode == SimState.Mode.ROUTE || SimState.mode == SimState.Mode.JOYSTICK) {
                    paused = true;
                    SimState.routePaused = true;
                    updateNotification();
                    SimState.notifyChanged();
                }
                break;
            case ACTION_RESUME:
                if (SimState.mode == SimState.Mode.ROUTE || SimState.mode == SimState.Mode.JOYSTICK) {
                    paused = false;
                    lastTick = SystemClock.elapsedRealtime();
                    SimState.routePaused = false;
                    updateNotification();
                    SimState.notifyChanged();
                }
                break;
            case ACTION_STOP:
                finish(true);
                break;
            default:
                break;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        ticking = false;
        if (SimState.mode != SimState.Mode.IDLE) {
            // 被 stopService 或系统回收：补记一条历史再收尾
            recordHistory();
            resetState();
        }
        JoystickOverlay.hideStatic(this);
        RouteOverlay.hideStatic();
        instance = null;
        cleanupProviders();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------- 启动各模式 ----------------

    private boolean preflight() {
        if (!Perms.hasLocation(this)) {
            failStart("缺少定位权限，请先授予定位权限后再开始模拟");
            return false;
        }
        if (!Perms.canMock(this)) {
            failStart("尚未把「轻盈」设为模拟位置信息应用，请到开发者选项中选择");
            return false;
        }
        if (!ensureProviders()) {
            failStart("无法创建模拟定位源，请确认已在开发者选项中选中「轻盈」后重试");
            return false;
        }
        return true;
    }

    private void handleStartLocation(double lat, double lng) {
        if (!preflight()) return;
        boolean fresh = SimState.mode != SimState.Mode.LOCATION;
        if (fresh) {
            JoystickOverlay.hideStatic(this);
            route = null;
            SimState.routeId = null;
            SimState.routeName = null;
            SimState.routeTotal = 0;
            SimState.routeTravelled = 0;
            SimState.routePaused = false;
            elapsedMs = 0;
            curBearing = SimState.bearing;
            SimState.mode = SimState.Mode.LOCATION;
            SimState.realFusedAvailable = Prefs.showRealAndSim(this);
            SimState.error = null;
        }
        paused = false;
        curLat = lat;
        curLng = lng;
        curSpeed = 0f;
        SimState.lat = curLat;
        SimState.lng = curLng;
        SimState.bearing = curBearing;
        SimState.speed = 0f;
        SimState.elapsedMs = elapsedMs;
        lastTick = SystemClock.elapsedRealtime();
        writeLocation();
        updateNotification();
        ensureTicker();
        SimState.notifyChanged();
    }

    private void handleStartRoute() {
        Route r = SimState.pendingRoute;
        SimState.pendingRoute = null;
        if (r == null || r.points.size() < 2) {
            failStart("路线至少需要 2 个途经点");
            return;
        }
        if (!preflight()) return;
        JoystickOverlay.hideStatic(this);
        route = r.copy();
        paused = false;
        routeBackward = false;
        travelled = 0;
        elapsedMs = 0;
        lastTick = SystemClock.elapsedRealtime();
        SimState.mode = SimState.Mode.ROUTE;
        SimState.realFusedAvailable = Prefs.showRealAndSim(this);
        SimState.error = null;
        SimState.routeId = route.id;
        SimState.routeName = route.name;
        SimState.routePlayMode = route.playMode;
        SimState.routeSpeedMode = route.speedMode;
        SimState.routeTotal = route.distance();
        SimState.routeTravelled = 0;
        SimState.routePaused = false;
        SimState.routeBackward = false;
        SimState.elapsedMs = 0;
        curSpeed = Prefs.speed(this, route.speedMode);
        applyRoutePosition(0, false);
        writeLocation();
        updateNotification();
        ensureTicker();
        SimState.notifyChanged();
        if (Prefs.routeOverlay(this)) RouteOverlay.show(this);
    }

    private void handleStartJoystick() {
        if (!Perms.canOverlay(this)) {
            failStart("需要悬浮窗权限才能显示悬浮摇杆");
            return;
        }
        if (!preflight()) return;
        route = null;
        paused = false;
        elapsedMs = 0;
        lastTick = SystemClock.elapsedRealtime();
        if (SimState.hasSimPos()) {
            curLat = SimState.lat;
            curLng = SimState.lng;
        } else if (SimState.hasReal) {
            // 真实的当前位置直接作为摇杆起点
            curLat = SimState.realLat;
            curLng = SimState.realLng;
        } else {
            curLat = DEFAULT_LAT;
            curLng = DEFAULT_LNG;
        }
        curSpeed = 0f;
        joyMagnitude = 0f;
        SimState.mode = SimState.Mode.JOYSTICK;
        SimState.realFusedAvailable = Prefs.showRealAndSim(this);
        SimState.error = null;
        SimState.routeId = null;
        SimState.routeName = null;
        SimState.routeTotal = 0;
        SimState.routeTravelled = 0;
        SimState.routePaused = false;
        SimState.lat = curLat;
        SimState.lng = curLng;
        SimState.bearing = curBearing;
        SimState.speed = 0f;
        SimState.elapsedMs = 0;
        if (!JoystickOverlay.show(this)) {
            failStart("悬浮摇杆显示失败，请检查悬浮窗权限");
            return;
        }
        writeLocation();
        updateNotification();
        ensureTicker();
        SimState.notifyChanged();
    }

    /** 启动失败：给出原因、清理前台并退出。 */
    private void failStart(String msg) {
        SimState.error = msg;
        RouteOverlay.hideStatic();
        resetState();
        Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void resetState() {
        paused = false;
        route = null;
        routeBackward = false;
        travelled = 0;
        elapsedMs = 0;
        curSpeed = 0f;
        SimState.mode = SimState.Mode.IDLE;
        SimState.realFusedAvailable = false;
        SimState.routeId = null;
        SimState.routeName = null;
        SimState.routeTotal = 0;
        SimState.routeTravelled = 0;
        SimState.routePaused = false;
        SimState.routeBackward = false;
        SimState.elapsedMs = 0;
        SimState.speed = 0f;
        SimState.notifyChanged();
    }

    /** 正常结束：记录历史、清理并回到空闲。 */
    private void finish(boolean record) {
        handler.removeCallbacksAndMessages(null);
        ticking = false;
        if (SimState.mode != SimState.Mode.IDLE) {
            if (record) recordHistory();
        }
        JoystickOverlay.hideStatic(this);
        RouteOverlay.hideStatic();
        cleanupProviders();
        resetState();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void recordHistory() {
        if (elapsedMs < 300 || SimState.mode == SimState.Mode.IDLE) return;
        long sec = elapsedMs / 1000;
        long now = System.currentTimeMillis();
        if (SimState.mode == SimState.Mode.LOCATION) {
            Storage.addHistory(this, new RunRecord(Storage.newId(), "location", "定点模拟",
                    Geo.formatCoord(curLat, curLng), curLat, curLng, sec, now));
        } else if (SimState.mode == SimState.Mode.ROUTE && route != null) {
            String detail = "已走 " + Geo.formatDistance(SimState.routeTravelled) + " / "
                    + Geo.formatDistance(SimState.routeTotal) + " · " + Route.playLabel(route.playMode)
                    + " · " + Prefs.speedLabel(route.speedMode);
            Storage.addHistory(this, new RunRecord(Storage.newId(), "route", route.name, detail,
                    curLat, curLng, sec, now));
        } else if (SimState.mode == SimState.Mode.JOYSTICK) {
            Storage.addHistory(this, new RunRecord(Storage.newId(), "joystick", "摇杆移动",
                    Geo.formatCoord(curLat, curLng), curLat, curLng, sec, now));
        }
    }

    // ---------------- 定时推进 ----------------

    private void ensureTicker() {
        if (ticking) return;
        ticking = true;
        handler.postDelayed(ticker, 100);
    }

    private void tick() {
        if (SimState.mode == SimState.Mode.IDLE) {
            ticking = false;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long dtMs = Math.max(0, Math.min(1500, now - lastTick));
        lastTick = now;
        if (!paused) elapsedMs += dtMs;
        double dt = dtMs / 1000.0;

        SimState.Mode m = SimState.mode;
        if (m == SimState.Mode.LOCATION) {
            curSpeed = 0f;
        } else if (m == SimState.Mode.ROUTE) {
            if (!paused) {
                if (!advanceRoute(dt)) {
                    return; // 单次路线已走完并自动结束
                }
            }
        } else if (m == SimState.Mode.JOYSTICK) {
            if (!paused) advanceJoystick(dt);
        }

        writeLocation();
        SimState.lat = curLat;
        SimState.lng = curLng;
        SimState.bearing = curBearing;
        SimState.speed = curSpeed;
        SimState.elapsedMs = elapsedMs;
        SimState.routeTravelled = travelled;
        SimState.routeBackward = routeBackward;
        SimState.routePaused = paused;
        SimState.notifyChanged();
        if (now - lastNotif > 900) {
            lastNotif = now;
            updateNotification();
        }
        handler.postDelayed(ticker, Math.max(50, Prefs.intervalMs(this)));
    }

    /** 推进路线。返回 false 表示单次路线已结束（服务已停止）。 */
    private boolean advanceRoute(double dt) {
        if (route == null) {
            finish(true);
            return false;
        }
        double total = SimState.routeTotal > 0 ? SimState.routeTotal : route.distance();
        if (total <= 0) {
            finish(true);
            return false;
        }
        float sp = Prefs.speed(this, route.speedMode);
        double step = sp * dt;
        String pm = route.playMode;
        if ("loop".equals(pm)) {
            travelled = (travelled + step) % total;
            routeBackward = false;
            applyRoutePosition(travelled, false);
        } else if ("roundtrip".equals(pm)) {
            if (!routeBackward) {
                travelled += step;
                if (travelled >= total) {
                    routeBackward = true;
                    double over = travelled - total;
                    travelled = Math.max(0, total - over);
                }
            } else {
                travelled -= step;
                if (travelled <= 0) {
                    routeBackward = false;
                    travelled = Math.min(total, -travelled);
                }
            }
            applyRoutePosition(travelled, routeBackward);
        } else {
            travelled += step;
            if (travelled >= total) {
                travelled = total;
                applyRoutePosition(total, false);
                curSpeed = 0f;
                SimState.lat = curLat;
                SimState.lng = curLng;
                SimState.bearing = curBearing;
                SimState.routeTravelled = total;
                SimState.speed = 0f;
                finish(true);
                Toast.makeText(getApplicationContext(), "路线模拟已完成", Toast.LENGTH_SHORT).show();
                return false;
            }
            applyRoutePosition(travelled, false);
        }
        curSpeed = sp;
        return true;
    }

    /** 按沿路线走过的距离计算当前位置与方位。 */
    private void applyRoutePosition(double dist, boolean backward) {
        if (route == null || route.points.size() < 2) return;
        double remain = Math.max(0, dist);
        int n = route.points.size();
        for (int i = 1; i < n; i++) {
            Place a = route.points.get(i - 1), b = route.points.get(i);
            double seg = Geo.distance(a.lat, a.lng, b.lat, b.lng);
            if (remain <= seg || i == n - 1) {
                double f = seg <= 0 ? 0 : Math.min(1, remain / seg);
                curLat = a.lat + (b.lat - a.lat) * f;
                curLng = a.lng + (b.lng - a.lng) * f;
                float br = Geo.bearing(a.lat, a.lng, b.lat, b.lng);
                curBearing = backward ? (br + 180f) % 360f : br;
                return;
            }
            remain -= seg;
        }
    }

    private void advanceJoystick(double dt) {
        float mag = joyMagnitude;
        if (mag < 0.07f) {
            curSpeed = 0f;
            return;
        }
        float maxSpeed = Prefs.speed(this, "cycle");
        float sp = mag * maxSpeed;
        double[] np = Geo.offset(curLat, curLng, sp * dt, joyBearing);
        curLat = np[0];
        curLng = np[1];
        curBearing = joyBearing;
        curSpeed = sp;
    }

    // ---------------- 系统定位源 ----------------

    private boolean ensureProviders() {
        if (providersReady) return true;
        providers.clear();
        boolean mockDenied = false;
        try {
            addProvider("gps", false);
        } catch (SecurityException se) {
            mockDenied = true;
        } catch (Throwable ignored) {
        }
        try {
            addProvider("network", true);
        } catch (SecurityException se) {
            mockDenied = true;
        } catch (Throwable ignored) {
        }
        if (!Prefs.showRealAndSim(this)) {
            // 仅显示虚拟位置时，连同 fused 一起接管，覆盖更彻底
            try {
                addProvider("fused", false);
            } catch (Throwable ignored) {
                // 部分系统不允许接管 fused，忽略即可，GPS/网络源仍可工作
            }
        }
        // 开启“同时显示原始与虚拟位置”时保留 fused 为真实来源，供蓝点使用（不写入模拟值）
        if (mockDenied && providers.isEmpty()) {
            return false;
        }
        providersReady = !providers.isEmpty();
        return providersReady;
    }

    private void addProvider(String name, boolean network) {
        try {
            lm.removeTestProvider(name);
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT >= 31) {
            if (network) {
                lm.addTestProvider(name, true, false, true, true, true, true, true,
                        ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_COARSE);
            } else {
                lm.addTestProvider(name, false, true, false, false, true, true, true,
                        ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE);
            }
        } else {
            if (network) {
                lm.addTestProvider(name, true, false, true, true, true, true, true,
                        Criteria.POWER_LOW, Criteria.ACCURACY_COARSE);
            } else {
                lm.addTestProvider(name, false, true, false, false, true, true, true,
                        Criteria.POWER_HIGH, Criteria.ACCURACY_FINE);
            }
        }
        try {
            if (!lm.isProviderEnabled(name)) lm.setTestProviderEnabled(name, true);
        } catch (Throwable ignored) {
            lm.setTestProviderEnabled(name, true);
        }
        providers.add(name);
    }

    private void cleanupProviders() {
        if (lm == null) return;
        for (String name : providers) {
            try {
                lm.setTestProviderEnabled(name, false);
            } catch (Throwable ignored) {
            }
            try {
                lm.removeTestProvider(name);
            } catch (Throwable ignored) {
            }
        }
        providers.clear();
        providersReady = false;
    }

    private void writeLocation() {
        if (lm == null || providers.isEmpty()) return;
        String outSys = Prefs.outputCoord(this);
        double[] out = Geo.fromWgs(curLat, curLng, outSys);
        double outLat = out[0], outLng = out[1];
        float acc = Prefs.accuracy(this);
        float alt = Prefs.altitude(this);
        for (String name : providers) {
            try {
                Location loc = new Location(name);
                loc.setLatitude(outLat);
                loc.setLongitude(outLng);
                loc.setAltitude(alt);
                loc.setAccuracy("gps".equals(name) ? acc : Math.max(25f, acc * 3f));
                loc.setBearing(curBearing);
                loc.setSpeed(curSpeed);
                loc.setTime(System.currentTimeMillis());
                loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
                if ("gps".equals(name)) {
                    Bundle b = new Bundle();
                    b.putInt("satellites", 9);
                    loc.setExtras(b);
                }
                lm.setTestProviderLocation(name, loc);
            } catch (Throwable ignored) {
                // 单个定位源写入失败不影响其他源
            }
        }
    }

    // ---------------- 通知 ----------------

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "位置模拟状态", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("显示正在进行的模拟定位与路线回放状态");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(String title, String text) {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_pin)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        if (SimState.mode != SimState.Mode.IDLE && !paused) {
            PendingIntent stop = PendingIntent.getService(this, 1,
                    new Intent(this, MockService.class).setAction(ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, "停止", stop).build());
        }
        return b.build();
    }

    private void updateNotification() {
        if (!fgOk) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        String title, text;
        SimState.Mode m = SimState.mode;
        if (m == SimState.Mode.LOCATION) {
            title = "正在模拟位置";
            text = Geo.formatCoord(SimState.lat, SimState.lng) + " · 已运行 " + Geo.formatClock(elapsedMs);
        } else if (m == SimState.Mode.ROUTE) {
            title = route == null ? "路线模拟" : route.name;
            text = "路线回放 · " + Geo.formatDistance(SimState.routeTravelled) + " / "
                    + Geo.formatDistance(SimState.routeTotal)
                    + (paused ? " · 已暂停" : " · " + Geo.formatClock(elapsedMs));
        } else if (m == SimState.Mode.JOYSTICK) {
            title = "摇杆控制中";
            text = "拖动悬浮摇杆移动 · " + Geo.formatClock(elapsedMs);
        } else {
            title = "位置模拟已结束";
            text = "点击通知返回应用";
        }
        nm.notify(NOTIF_ID, buildNotification(title, text));
    }
}
