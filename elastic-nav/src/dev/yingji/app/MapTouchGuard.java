package dev.yingji.app;

import android.graphics.Matrix;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Field;

/**
 * 地图触摸守护（装在 LocationTab 的 MapView 上，监听但不消费事件）：
 * <ul>
 *   <li><b>降低双指旋转灵敏度</b>：MapView 自带的双指手势会把两指连线角度变化 1:1 地转成地图旋转，
 *       捏合放大时手指稍微不对称地图就会跟着转。这里在事件进入 MapView 之前，把两指连线角度的
 *       变化用绕中点的反向等距旋转抵消（保留 {@link #ROTATE_KEEP} 比例），不改变两指距离与中点，
 *       所以缩放、平移保持原样，旋转不再抢戏；</li>
 *   <li>把触摸交给 {@link HiddenSearchController}：落在搜索框内的触摸被吞掉（防拖动地图），
 *       落在外部时收起搜索框（点击外部收起）。</li>
 * </ul>
 */
final class MapTouchGuard implements View.OnTouchListener {

    /** 双指旋转保留比例：0 = 完全不让双指手势旋转地图（默认），1 = 原生行为。 */
    private static final float ROTATE_KEEP = 0f;

    private final HiddenSearchController search;
    private final Object mapObj;
    private final Field fFinger0;
    private final Field fFinger1;
    private final float[] prev0 = new float[2];
    private final float[] prev1 = new float[2];
    private boolean hasPrev;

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
        if (ROTATE_KEEP < 0.999f) {
            try {
                dampRotation(event);
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 抵消双指连线角度的变化（绕两指中点反向旋转事件），保持距离与中点不变。 */
    private void dampRotation(MotionEvent e) {
        int action = e.getActionMasked();
        if (e.getPointerCount() < 2) {
            hasPrev = false;
            return;
        }
        int i0 = indexOfFinger(e, fFinger0, 0);
        int i1 = indexOfFinger(e, fFinger1, 1);
        if (i0 < 0 || i1 < 0 || i0 == i1) {
            hasPrev = false;
            return;
        }
        float x0 = e.getX(i0);
        float y0 = e.getY(i0);
        float x1 = e.getX(i1);
        float y1 = e.getY(i1);

        if (action != MotionEvent.ACTION_MOVE || !hasPrev) {
            prev0[0] = x0;
            prev0[1] = y0;
            prev1[0] = x1;
            prev1[1] = y1;
            hasPrev = true;
            return;
        }

        double aPrev = Math.atan2(prev1[1] - prev0[1], prev1[0] - prev0[0]);
        double aCur = Math.atan2(y1 - y0, x1 - x0);
        double delta = Math.toDegrees(aCur - aPrev);
        while (delta > 180.0) delta -= 360.0;
        while (delta < -180.0) delta += 360.0;

        double fix = -delta * (1.0 - ROTATE_KEEP);
        if (Math.abs(fix) > 0.01) {
            float mx = (x0 + x1) * 0.5f;
            float my = (y0 + y1) * 0.5f;
            Matrix m = new Matrix();
            m.setRotate((float) fix, mx, my);
            e.transform(m);
        }

        // 以 MapView 实际收到（变换后）的坐标作为下一帧基准
        prev0[0] = e.getX(i0);
        prev0[1] = e.getY(i0);
        prev1[0] = e.getX(i1);
        prev1[1] = e.getY(i1);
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
