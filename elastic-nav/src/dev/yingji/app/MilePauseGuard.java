package dev.yingji.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;

/**
 * 「按里程暂停」：直接内置到每条路线上。
 *
 * <p>在路线页的每张路线卡片底部注入一行「按里程暂停 [__] 公里后暂停」，
 * 数值按键保存（按路线 id 单独存储），回放该路线累计到设定公里数时，通过
 * {@code MockService.pause} 暂停行进 —— 位置保持不动、<b>模拟不会结束</b>。
 * 之后可在悬浮窗手动继续；本轮回放结束或里程归零后自动重置，下一轮重新计数。</p>
 */
final class MilePauseGuard implements SimState.Listener {

    private static final String PREFS = "nav_lab_ext";
    private static final String KEY_PREFIX = "pause_km_";

    private static final int FIELD_FILL = 0xFF272A2F;
    private static final int FIELD_STROKE = 0xFF34373C;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT2 = 0xB3FFFFFF;
    private static final int TEXT3 = 0x66FFFFFF;

    private static Field F_ROUTE_ID;
    private static Field F_MODE;
    private static Field F_TRAVELLED;
    private static Field F_PAUSED;
    private static Field F_ARRIVED;
    private static Field F_ROUTE_ID_SIM;
    private static Method M_PAUSE;
    private static Method M_ROUTES;
    private static boolean REFLECT_READY;
    private static boolean REFLECT_TRIED;

    private final MainActivity act;
    private final SharedPreferences prefs;

    private LinearLayout list;
    private final IdentityHashMap<View, DecoratedRow> decorated = new IdentityHashMap<>();

    private boolean attached;
    private boolean ensuring;
    private boolean triggered;
    private double lastTravelled;

    private static final class DecoratedRow {
        final String routeId;
        final View container;
        final EditText input;
        boolean restoring;

        DecoratedRow(String routeId, View container, EditText input) {
            this.routeId = routeId;
            this.container = container;
            this.input = input;
        }
    }

    MilePauseGuard(MainActivity act) {
        this.act = act;
        this.prefs = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    void start() {
        if (!attached) {
            attached = true;
            try {
                SimState.addListener(this);
            } catch (Throwable ignored) {
            }
        }
        check();
    }

    void stop() {
        if (!attached) return;
        attached = false;
        try {
            SimState.removeListener(this);
        } catch (Throwable ignored) {
        }
    }

    /** 路线页出现时调用：安装层级监听并给每张路线卡片挂上「按里程暂停」行。 */
    void attachRouteTab(Object routeTab) {
        try {
            if (list == null) {
                Field f = routeTab.getClass().getDeclaredField("list");
                f.setAccessible(true);
                Object v = f.get(routeTab);
                if (!(v instanceof LinearLayout)) return;
                list = (LinearLayout) v;
                list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                    @Override
                    public void onChildViewAdded(View parent, View child) {
                        scheduleDecorate();
                    }

                    @Override
                    public void onChildViewRemoved(View parent, View child) {
                        scheduleDecorate();
                    }
                });
            }
            decorateCards();
        } catch (Throwable ignored) {
        }
    }

    private void scheduleDecorate() {
        if (ensuring || list == null) return;
        ensuring = true;
        list.post(new Runnable() {
            @Override
            public void run() {
                ensuring = false;
                decorateCards();
            }
        });
    }

    /** 按列表顺序把可点击的路线卡片与路线数据一一对应，注入/刷新设置行。 */
    private void decorateCards() {
        if (list == null) return;
        ensureReflect();
        if (!REFLECT_READY || M_ROUTES == null || F_ROUTE_ID == null) return;
        List<?> routes;
        try {
            Object r = M_ROUTES.invoke(null, act);
            if (!(r instanceof List)) return;
            routes = (List<?>) r;
        } catch (Throwable t) {
            return;
        }
        int routeIndex = 0;
        for (int i = 0; i < list.getChildCount() && routeIndex < routes.size(); i++) {
            View child = list.getChildAt(i);
            if (!looksLikeRouteCard(child)) continue;
            Object route = routes.get(routeIndex++);
            String id = null;
            try {
                id = (String) F_ROUTE_ID.get(route);
            } catch (Throwable ignored) {
            }
            if (id == null || id.isEmpty()) continue;
            try {
                decorateCard(child, id);
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean looksLikeRouteCard(View v) {
        return v instanceof LinearLayout && v.isClickable();
    }

    private void decorateCard(View card, String routeId) {
        DecoratedRow row = decorated.get(card);
        if (row != null && routeId.equals(row.routeId) && row.container.getParent() == card) {
            return;
        }
        if (row != null && row.container.getParent() instanceof ViewGroup) {
            ((ViewGroup) row.container.getParent()).removeView(row.container);
        }
        row = buildRow(routeId);
        decorated.put(card, row);
        ((ViewGroup) card).addView(row.container, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private DecoratedRow buildRow(final String routeId) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), dp(10), 0);

        TextView label = new TextView(act);
        label.setText("按里程暂停");
        label.setTextSize(12);
        label.setTextColor(TEXT2);
        row.addView(label, wrapWrap());

        final EditText et = new EditText(act);
        et.setHint("不启用");
        et.setHintTextColor(TEXT3);
        et.setTextColor(TEXT);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setGravity(Gravity.CENTER);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(FIELD_FILL);
        bg.setCornerRadius(dp(10));
        bg.setStroke(Math.max(1, dp(1)), FIELD_STROKE);
        et.setBackground(bg);
        et.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(62), dp(32));
        elp.leftMargin = dp(8);
        elp.rightMargin = dp(4);
        row.addView(et, elp);

        TextView unit = new TextView(act);
        unit.setText("公里后暂停");
        unit.setTextSize(12);
        unit.setTextColor(TEXT2);
        row.addView(unit, wrapWrap());

        final DecoratedRow r = new DecoratedRow(routeId, row, et);
        r.restoring = true;
        try {
            et.setText(prefs.getString(KEY_PREFIX + routeId, ""));
        } catch (Throwable ignored) {
        }
        r.restoring = false;
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (r.restoring) return;
                String v = s == null ? "" : s.toString().trim();
                if (!v.matches("\\d{0,3}(\\.\\d{0,2})?")) return;
                try {
                    prefs.edit().putString(KEY_PREFIX + routeId, v).apply();
                } catch (Throwable ignored) {
                }
            }
        });
        return r;
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ------------------------------------------------------------------
    // 状态监听与触发
    // ------------------------------------------------------------------

    @Override
    public void onSimChanged() {
        check();
    }

    private void check() {
        try {
            ensureReflect();
            if (!REFLECT_READY) return;
            Object mode = F_MODE.get(null);
            boolean route = mode != null && "ROUTE".equals(String.valueOf(mode));
            double travelled = F_TRAVELLED != null ? F_TRAVELLED.getDouble(null) : 0;
            boolean paused = F_PAUSED != null && F_PAUSED.getBoolean(null);
            boolean arrived = F_ARRIVED != null && F_ARRIVED.getBoolean(null);
            String rid = F_ROUTE_ID_SIM != null ? (String) F_ROUTE_ID_SIM.get(null) : null;

            if (!route || rid == null) {
                triggered = false;
            } else {
                if (triggered && travelled + 0.5 < lastTravelled) {
                    // 新一轮回放（里程从头开始累计）
                    triggered = false;
                }
                double km = targetKm(rid);
                if (km > 0 && !triggered && !paused && !arrived && travelled >= km * 1000.0) {
                    triggered = true;
                    pauseRoute();
                    toast("已到达 " + trimKm(km) + " 公里，已暂停行进，模拟保持");
                }
            }
            lastTravelled = travelled;
        } catch (Throwable ignored) {
        }
    }

    private double targetKm(String routeId) {
        try {
            String s = prefs.getString(KEY_PREFIX + routeId, "");
            if (s == null) return 0;
            s = s.trim();
            if (s.isEmpty()) return 0;
            double v = Double.parseDouble(s);
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0) return 0;
            return v;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String trimKm(double km) {
        if (Math.abs(km - Math.rint(km)) < 0.0005) {
            return String.valueOf((long) Math.rint(km));
        }
        String s = String.format(Locale.US, "%.2f", km);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private void pauseRoute() {
        try {
            ensureReflect();
            if (M_PAUSE != null) M_PAUSE.invoke(null, act);
        } catch (Throwable ignored) {
        }
    }

    private void toast(String msg) {
        try {
            Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    private static void ensureReflect() {
        if (REFLECT_TRIED) return;
        REFLECT_TRIED = true;
        try {
            Class<?> ss = Class.forName("dev.yingji.app.SimState");
            F_MODE = accessible(ss, "mode");
            F_TRAVELLED = accessible(ss, "routeTravelled");
            F_PAUSED = accessible(ss, "routePaused");
            F_ARRIVED = accessible(ss, "routeArrived");
            F_ROUTE_ID_SIM = accessible(ss, "routeId");

            Class<?> routeCls = Class.forName("dev.yingji.app.Route");
            F_ROUTE_ID = accessible(routeCls, "id");

            Class<?> storage = Class.forName("dev.yingji.app.Storage");
            Method routes = storage.getDeclaredMethod("routes", Context.class);
            routes.setAccessible(true);
            M_ROUTES = routes;

            Class<?> ms = Class.forName("dev.yingji.app.MockService");
            Method pause = ms.getDeclaredMethod("pause", Context.class);
            pause.setAccessible(true);
            M_PAUSE = pause;

            REFLECT_READY = F_MODE != null && F_TRAVELLED != null && M_PAUSE != null
                    && F_ROUTE_ID != null && M_ROUTES != null;
        } catch (Throwable t) {
            REFLECT_READY = false;
        }
    }

    private static Field accessible(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    private int dp(float value) {
        return Math.round(value * act.getResources().getDisplayMetrics().density);
    }
}
