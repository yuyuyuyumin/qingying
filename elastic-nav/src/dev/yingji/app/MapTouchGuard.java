package dev.yingji.app;

import android.graphics.Matrix;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Field;

/**
 * 地图触摸守护（装在 LocationTab 的 MapView 上，监听但不消费事件）：
 * <ul>
 *   <li><b>驯服双指旋转</b>：MapView 原生把两指连线的角度变化 1:1 转成地图旋转，
 *       捏合放大时两指稍不对称地图就跟着转。这里保留双指旋转手势但做了两件事：
 *       ① 旋转死区 {@link #ROTATE_DEADZONE_DEG}：累计角度变化没超过死区前不旋转，吸附捏合时的轻微偏转；
 *       ② 超过死区后只按 {@link #ROTATE_KEEP} 的比例施加旋转（默认 35%）。
 *       实现方式是在事件进入 MapView 之前，绕两指中点做等距的旋转修正（不改变两指距离与中点），
 *       所以缩放、平移与原生完全一致；</li>
 *   <li>把触摸交给 {@link HiddenSearchController}：落在搜索框内的触摸被吞掉（防拖动地图），
 *       落在外部时收起搜索框（点击外部收起）。</li>
 * </ul>
 */
final class MapTouchGuard implements View.OnTouchListener {

    /** 双指旋转保留比例：0.35 = 原生灵敏度的 35%；0 = 禁用双指旋转，1 = 原生行为。 */
    private static final float ROTATE_KEEP = 0.35f;
    /** 旋转死区（度）：本次手势累计的角度变化在死区内不旋转（防止捏合缩放时被误判成旋转）。 */
    private static final float ROTATE_DEADZONE_DEG = 6f;

    private final HiddenSearchController search;
    private final Object mapObj;
    private final Field fFinger0;
    private final Field fFinger1;

    // 双指旋转状态
    private boolean tracking;
    private float rawPrevAngle;    // 上一帧两指真实连线角度（未修正）
    private float seenPrevAngle;   // 上一帧 MapView 实际看到的连线角度（修正后）
    private float accumRaw;        // 本次手势累计的原始角度变化
    private float applied;         // 已施加给 MapView 的累计旋转角

    MapTouchGuard(Object locationTab, HiddenSearchController search) {
        this.search = search;
        Object map = null;
        View mapView = null;
        Field f0 = null;
        Field f1 = null;
        try {
            Field fm = locationTab.getClass().getDeclaredField("map");
            fm.setAccessible(true);
            map = fm.get(locationTab);
            if (map instanceof View) mapView = (View) map;
            try {
                f0 = map.getClass().getDeclaredField("fingerId0");
                f0.setAccessible(true);
            } catch (Throwable ignored) {
                f0 = null;
            }
            try {
                f1 = map.getClass().getDeclaredField("fingerId1");
                f1.setAccessible(true);
            } catch (Throwable ignored) {
                f1 = null;
            }
        } catch (Throwable ignored) {
        }
        this.mapObj = map;
        this.fFinger0 = f0;
        this.fFinger1 = f1;
        if (mapView != null) {
            mapView.setOnTouchListener(this);
        }
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        if (search != null && search.onMapTouch(event)) {
            return true;
        }
        if (ROTATE_KEEP < 0.999f || ROTATE_DEADZONE_DEG > 0f) {
            try {
                dampRotation(event);
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 双指旋转：死区 + 比例，绕两指中点等距修正事件，缩放/平移不受影响。 */
    private void dampRotation(MotionEvent e) {
        int action = e.getActionMasked();
        if (e.getPointerCount() < 2) {
            tracking = false;
            return;
        }
        int i0 = indexOfFinger(e, fFinger0, 0);
        int i1 = indexOfFinger(e, fFinger1, 1);
        if (i0 < 0 || i1 < 0 || i0 == i1) {
            tracking = false;
            return;
        }
        float x0 = e.getX(i0);
        float y0 = e.getY(i0);
        float x1 = e.getX(i1);
        float y1 = e.getY(i1);
        float rawAngle = (float) Math.toDegrees(Math.atan2(y1 - y0, x1 - x0));

        if (action != MotionEvent.ACTION_MOVE || !tracking) {
            tracking = true;
            rawPrevAngle = rawAngle;
            seenPrevAngle = rawAngle;
            accumRaw = 0f;
            applied = 0f;
            return;
        }

        float dRaw = wrapDeg(rawAngle - rawPrevAngle);
        rawPrevAngle = rawAngle;
        accumRaw = wrapDeg(accumRaw + dRaw);

        float abs = Math.abs(accumRaw);
        float target = abs <= ROTATE_DEADZONE_DEG
                ? 0f
                : Math.signum(accumRaw) * (abs - ROTATE_DEADZONE_DEG) * ROTATE_KEEP;
        float deltaApply = target - applied;
        applied = target;

        // 让 MapView 看到的连线角度 = 上一帧它看到的角度 + 本帧应施加的旋转量
        float wantSeen = wrapDeg(seenPrevAngle + deltaApply);
        float fix = wrapDeg(wantSeen - rawAngle);
        if (Math.abs(fix) > 0.01f) {
            float mx = (x0 + x1) * 0.5f;
            float my = (y0 + y1) * 0.5f;
            Matrix m = new Matrix();
            m.setRotate(fix, mx, my);
            e.transform(m);
        }
        seenPrevAngle = wantSeen;
    }

    private static float wrapDeg(float deg) {
        while (deg > 180f) deg -= 360f;
        while (deg < -180f) deg += 360f;
        return deg;
    }

    private int indexOfFinger(MotionEvent e, Field field, int fallbackIndex) {
        int id = -1;
        if (field != null && mapObj != null) {
            try {
                id = field.getInt(mapObj);
            } catch (Throwable ignored) {
                id = -1;
            }
        }
        int idx = id >= 0 ? e.findPointerIndex(id) : -1;
        if (idx < 0 || idx >= e.getPointerCount()) {
            idx = fallbackIndex < e.getPointerCount() ? fallbackIndex : -1;
        }
        return idx;
    }
}
