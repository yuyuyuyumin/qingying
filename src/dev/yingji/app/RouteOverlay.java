package dev.yingji.app;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Locale;

/**
 * 路线模拟悬浮控制窗：在其他应用上层显示路线进度、里程、剩余时间，
 * 可拖动、可折叠，并可实时切换速度模式 / 播放方式、微调速度、暂停继续、打开编辑或停止。
 * 仅当路线模拟进行中且本应用不在前台时显示；权限不足或开关关闭时不显示。
 */
public final class RouteOverlay {
    private RouteOverlay() {}

    private static RouteOverlay inst;
    private static boolean ownAppVisible = false;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable VIS_TASK = new Runnable() {
        @Override
        public void run() {
            if (inst != null) inst.applyVisibility();
        }
    };

    private static final String[] SPEED = {"walk", "run", "cycle"};
    private static final String[] PLAY = {"once", "loop", "roundtrip"};
    private static final String[] PLAY_LABEL = {"单次", "循环", "往返"};

    private Context ctx;
    private WindowManager wm;
    private LinearLayout root;
    private WindowManager.LayoutParams lp;
    private boolean collapsed = false;

    private LinearLayout expandedBody;
    private LinearLayout collapsedRow;
    private TextView nameTv, nameMiniTv, statTv, etaTv, infoTv, speedValTv, pauseBtn, editBtn, stopBtn;
    private ProgressBar bar;
    private ImageView miniPause;
    private final TextView[] speedChips = new TextView[3];
    private final TextView[] playChips = new TextView[3];
    private String lastSpeed = null;
    private String lastPlay = null;

    private final SimState.Listener simListener = new SimState.Listener() {
        @Override
        public void onSimChanged() {
            if (route1() && SimState.mode != SimState.Mode.ROUTE) {
                hideStatic();
                return;
            }
            if (root != null) updateAll();
        }
    };

    private boolean route1() {
        return SimState.mode == SimState.Mode.ROUTE;
    }

    private RouteOverlay(Context c) {
        this.ctx = c;
        this.wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        attach();
    }

    // ---------------- 静态入口 ----------------

    public static boolean isShowing() {
        return inst != null;
    }

    /** 路线模拟启动时调用：仅在开关打开且具备悬浮窗权限时创建悬浮窗。 */
    public static void show(Context c) {
        if (!Prefs.routeOverlay(c) || !Perms.canOverlay(c)) return;
        if (inst != null) {
            inst.updateAll();
            inst.applyVisibility();
            return;
        }
        try {
            inst = new RouteOverlay(c.getApplicationContext());
        } catch (Throwable t) {
            inst = null;
        }
    }

    public static void hideStatic() {
        RouteOverlay o = inst;
        inst = null;
        if (o != null) o.detach();
    }

    /** 本应用界面是否在前台：在前台时隐藏（应用内已有完整控制面板），离开后显示。 */
    public static void setOwnAppVisible(boolean visible) {
        ownAppVisible = visible;
        MAIN.removeCallbacks(VIS_TASK);
        if (visible) {
            if (inst != null) inst.applyVisibility();
        } else {
            // 延迟显示，避免 Activity 切换瞬间闪烁
            MAIN.postDelayed(VIS_TASK, 450);
        }
    }

    // ---------------- 构建界面 ----------------

    private int dp(float v) {
        return Ui.dp(ctx, v);
    }

    private void attach() {
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int cardW = dm.widthPixels - dp(24);

        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.roundStroke(0xF41A1C1F, 0xFF3A3E45, 1, 22, ctx));
        root.setPadding(dp(14), dp(4), dp(14), dp(12));

        // 顶部拖动条
        FrameLayout dragArea = new FrameLayout(ctx);
        View pill = new View(ctx);
        pill.setBackground(Ui.round(0xFF6B7079, 2, ctx));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(36), dp(4));
        plp.gravity = Gravity.CENTER;
        dragArea.addView(pill, plp);
        root.addView(dragArea, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)));
        dragArea.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY, downRawX, downRawY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = lp.x;
                        startY = lp.y;
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = (int) (startX + (e.getRawX() - downRawX));
                        lp.y = (int) (startY + (e.getRawY() - downRawY));
                        try {
                            wm.updateViewLayout(root, lp);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return false;
            }
        });

        // 展开内容
        expandedBody = new LinearLayout(ctx);
        expandedBody.setOrientation(LinearLayout.VERTICAL);
        root.addView(expandedBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 标题行：图标 + 路线名 + 折叠
        LinearLayout titleRow = Ui.row(ctx);
        FrameLayout iconWrap = new FrameLayout(ctx);
        iconWrap.setBackground(Ui.round(Ui.BLUE_SOFT, 15, ctx));
        ImageView icon = Ui.icon(ctx, R.drawable.ic_route, Ui.BLUE, 16);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(16), dp(16));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        titleRow.addView(iconWrap, new LinearLayout.LayoutParams(dp(30), dp(30)));
        nameTv = Ui.tv(ctx, "路线模拟", 15, Ui.WHITE, true);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nlp.leftMargin = dp(10);
        titleRow.addView(nameTv, nlp);
        ImageView collapseBtn = smallIconBtn(R.drawable.ic_compress);
        collapseBtn.setOnClickListener(v -> setCollapsed(true));
        titleRow.addView(collapseBtn);
        expandedBody.addView(titleRow);

        // 进度条
        bar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.BLUE));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.TRACK));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(7));
        blp.topMargin = dp(8);
        expandedBody.addView(bar, blp);

        // 里程 / 剩余时间
        LinearLayout statRow = Ui.row(ctx);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        expandedBody.addView(statRow, slp);
        statTv = Ui.tv(ctx, "", 14, Ui.WHITE, true);
        statRow.addView(statTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        etaTv = Ui.tv(ctx, "", 12, Ui.WHITE, false);
        etaTv.setGravity(Gravity.END);
        statRow.addView(etaTv);

        infoTv = Ui.tv(ctx, "", 12, Ui.WHITE, false);
        infoTv.setSingleLine(true);
        infoTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ilp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp2.topMargin = dp(3);
        expandedBody.addView(infoTv, ilp2);

        // 速度模式
        LinearLayout speedRow = Ui.row(ctx);
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srp.topMargin = dp(10);
        expandedBody.addView(speedRow, srp);
        for (int i = 0; i < 3; i++) {
            final String mode = SPEED[i];
            TextView chip = Ui.chip(ctx, Prefs.speedLabel(mode));
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) clp.leftMargin = dp(6);
            speedRow.addView(chip, clp);
            chip.setOnClickListener(v -> MockService.setRouteSpeedMode(mode));
            speedChips[i] = chip;
        }

        // 播放方式
        LinearLayout playRow = Ui.row(ctx);
        LinearLayout.LayoutParams prp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prp.topMargin = dp(6);
        expandedBody.addView(playRow, prp);
        for (int i = 0; i < 3; i++) {
            final String mode = PLAY[i];
            TextView chip = Ui.chip(ctx, PLAY_LABEL[i]);
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) clp.leftMargin = dp(6);
            playRow.addView(chip, clp);
            chip.setOnClickListener(v -> MockService.setRoutePlayMode(mode));
            playChips[i] = chip;
        }

        // 速度微调
        LinearLayout tuneRow = Ui.row(ctx);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trp.topMargin = dp(8);
        expandedBody.addView(tuneRow, trp);
        TextView minus = stepButton("−");
        minus.setContentDescription("减慢速度");
        minus.setOnClickListener(v -> adjustSpeed(-0.5f));
        tuneRow.addView(minus);
        speedValTv = Ui.tv(ctx, "", 14, Ui.WHITE, true);
        speedValTv.setGravity(Gravity.CENTER);
        tuneRow.addView(speedValTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView plus = stepButton("＋");
        plus.setContentDescription("加快速度");
        plus.setOnClickListener(v -> adjustSpeed(0.5f));
        tuneRow.addView(plus);

        // 操作按钮
        LinearLayout btnRow = Ui.row(ctx);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brp.topMargin = dp(10);
        expandedBody.addView(btnRow, brp);
        pauseBtn = Ui.tonal(ctx, "暂停", Ui.BLUE_SOFT, Ui.WHITE);
        pauseBtn.setTextSize(14);
        pauseBtn.setMinHeight(dp(42));
        pauseBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1));
        pauseBtn.setOnClickListener(v -> {
            if (SimState.routePaused) MockService.resume(ctx);
            else MockService.pause(ctx);
        });
        btnRow.addView(pauseBtn);
        editBtn = Ui.tonal(ctx, "编辑路线", Ui.SURFACE_2, Ui.WHITE);
        editBtn.setTextSize(14);
        editBtn.setMinHeight(dp(42));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(42), 1);
        elp.leftMargin = dp(8);
        editBtn.setLayoutParams(elp);
        editBtn.setOnClickListener(v -> openEditor());
        btnRow.addView(editBtn);
        stopBtn = Ui.tonal(ctx, "停止", Ui.RED_SOFT, Ui.WHITE);
        stopBtn.setTextSize(14);
        stopBtn.setMinHeight(dp(42));
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(0, dp(42), 1);
        stlp.leftMargin = dp(8);
        stopBtn.setLayoutParams(stlp);
        stopBtn.setOnClickListener(v -> MockService.stop(ctx));
        btnRow.addView(stopBtn);

        // 折叠状态行
        collapsedRow = Ui.row(ctx);
        collapsedRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crp.topMargin = dp(2);
        root.addView(collapsedRow, crp);

        FrameLayout miniIconWrap = new FrameLayout(ctx);
        miniIconWrap.setBackground(Ui.round(Ui.BLUE_SOFT, 13, ctx));
        ImageView miniIcon = Ui.icon(ctx, R.drawable.ic_route, Ui.BLUE, 14);
        FrameLayout.LayoutParams milp = new FrameLayout.LayoutParams(dp(14), dp(14));
        milp.gravity = Gravity.CENTER;
        miniIconWrap.addView(miniIcon, milp);
        collapsedRow.addView(miniIconWrap, new LinearLayout.LayoutParams(dp(26), dp(26)));

        nameMiniTv = Ui.tv(ctx, "", 14, Ui.WHITE, true);
        nameMiniTv.setSingleLine(true);
        nameMiniTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mnlp = new LinearLayout.LayoutParams(dp(170), ViewGroup.LayoutParams.WRAP_CONTENT);
        mnlp.leftMargin = dp(8);
        collapsedRow.addView(nameMiniTv, mnlp);

        miniPause = smallIconBtn(R.drawable.ic_pause);
        miniPause.setOnClickListener(v -> {
            if (SimState.routePaused) MockService.resume(ctx);
            else MockService.pause(ctx);
        });
        collapsedRow.addView(miniPause);
        ImageView expandBtn = smallIconBtn(R.drawable.ic_expand);
        expandBtn.setOnClickListener(v -> setCollapsed(false));
        collapsedRow.addView(expandBtn);

        SimState.addListener(simListener);

        lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        lp.gravity = Gravity.START | Gravity.TOP;
        lp.width = cardW;
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.x = dp(12);
        int sbRes = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        int sb = sbRes > 0 ? ctx.getResources().getDimensionPixelSize(sbRes) : dp(28);
        lp.y = sb + dp(8);
        wm.addView(root, lp);

        applyCollapse();
        applyVisibility();
        updateAll();
    }

    private ImageView smallIconBtn(int res) {
        ImageView v = new ImageView(ctx);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(Ui.WHITE));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setPadding(dp(9), dp(9), dp(9), dp(9));
        v.setBackground(Ui.borderlessRipple());
        v.setClickable(true);
        v.setFocusable(true);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        return v;
    }

    private TextView stepButton(String text) {
        TextView t = Ui.tv(ctx, text, 20, Ui.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(Ui.round(Ui.SURFACE_2, 20, ctx)));
        t.setClickable(true);
        t.setFocusable(true);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return t;
    }

    // ---------------- 交互 ----------------

    private void adjustSpeed(float deltaKmh) {
        String mode = currentSpeedMode();
        float curKmh = Prefs.speed(ctx, mode) * 3.6f;
        float next = Math.round((curKmh + deltaKmh) * 2f) / 2f;
        next = Math.max(1f, Math.min(80f, next));
        Prefs.setSpeed(ctx, mode, next / 3.6f);
        updateAll();
        // 让服务立即按新速度上报（无需等待下一次界面刷新）
        MockService.setRouteSpeedMode(mode);
    }

    private void openEditor() {
        try {
            Intent i = new Intent(ctx, RouteEditorActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (SimState.routeId != null) i.putExtra("routeId", SimState.routeId);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private void setCollapsed(boolean c) {
        collapsed = c;
        applyCollapse();
    }

    private void applyCollapse() {
        if (root == null) return;
        expandedBody.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        collapsedRow.setVisibility(collapsed ? View.VISIBLE : View.GONE);
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        lp.width = collapsed ? WindowManager.LayoutParams.WRAP_CONTENT : dm.widthPixels - dp(24);
        try {
            wm.updateViewLayout(root, lp);
        } catch (Throwable ignored) {
        }
    }

    private void applyVisibility() {
        if (root == null) return;
        boolean vis = SimState.mode == SimState.Mode.ROUTE && !ownAppVisible;
        try {
            root.setVisibility(vis ? View.VISIBLE : View.GONE);
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 刷新 ----------------

    private String currentSpeedMode() {
        String m = SimState.routeSpeedMode;
        if (!"run".equals(m) && !"cycle".equals(m)) return "walk";
        return m;
    }

    private String currentPlayMode() {
        String m = SimState.routePlayMode;
        if ("loop".equals(m) || "roundtrip".equals(m)) return m;
        return "once";
    }

    private void updateAll() {
        if (root == null) return;
        String name = SimState.routeName == null || SimState.routeName.trim().isEmpty()
                ? "路线模拟" : SimState.routeName.trim();
        double total = Math.max(0, SimState.routeTotal);
        double trav = Math.max(0, Math.min(total, SimState.routeTravelled));
        int pct = total > 0 ? (int) Math.round(trav / total * 100) : 0;
        int prog = total > 0 ? (int) Math.round(trav / total * 1000) : 0;
        boolean paused = SimState.routePaused;
        String sm = currentSpeedMode();
        String pm = currentPlayMode();
        float sp = Prefs.speed(ctx, sm);

        nameTv.setText(name);
        nameMiniTv.setText(name + " · " + pct + "%");
        bar.setProgress(Math.max(0, Math.min(1000, prog)));

        statTv.setText("已走 " + Geo.formatDistance(trav) + " / " + Geo.formatDistance(total));
        double remain = Math.max(0, total - trav);
        String eta;
        if (paused) {
            eta = "已暂停";
        } else if ("loop".equals(pm)) {
            eta = "循环播放中";
        } else if ("roundtrip".equals(pm)) {
            eta = SimState.routeBackward ? "返程中" : ("剩余约 " + Geo.formatDuration(remain / Math.max(0.1f, sp)));
        } else if (remain < 0.5) {
            eta = "即将到达终点";
        } else {
            eta = "剩余约 " + Geo.formatDuration(remain / Math.max(0.1f, sp));
        }
        etaTv.setText(eta);

        String info = Route.playLabel(pm) + " · " + Prefs.speedLabel(sm) + " "
                + String.format(Locale.US, "%.1f km/h", sp * 3.6f) + " · "
                + (paused ? "已暂停 " : "") + Geo.formatClock(SimState.elapsedMs);
        infoTv.setText(info);
        speedValTv.setText(String.format(Locale.US, "当前速度  %.1f km/h", sp * 3.6f));

        if (!sm.equals(lastSpeed)) {
            lastSpeed = sm;
            for (int i = 0; i < 3; i++) Ui.styleChip(speedChips[i], SPEED[i].equals(sm), ctx);
        }
        if (!pm.equals(lastPlay)) {
            lastPlay = pm;
            for (int i = 0; i < 3; i++) Ui.styleChip(playChips[i], PLAY[i].equals(pm), ctx);
        }
        pauseBtn.setText(paused ? "继续" : "暂停");
        miniPause.setImageResource(paused ? R.drawable.ic_play : R.drawable.ic_pause);
    }

    private void detach() {
        MAIN.removeCallbacks(VIS_TASK);
        SimState.removeListener(simListener);
        try {
            if (root != null && root.getParent() != null) wm.removeView(root);
        } catch (Throwable ignored) {
        }
        root = null;
    }
}
