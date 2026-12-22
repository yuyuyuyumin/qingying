package dev.yingji.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 路线编辑页：地图点选途经点、移动/删除、速度与播放方式设置、回放控制。 */
public class RouteEditorActivity extends Activity implements SimState.Listener {
    private static final String[] SPEED = {"walk", "run", "cycle"};
    private static final String[] PLAY = {"once", "loop", "roundtrip"};
    private static final int MAX_POINTS = 50;

    private Route route;
    private MapView map;
    private EditText nameEt;
    private TextView statsTv, hintTv;
    private final TextView[] speedChips = new TextView[3];
    private final TextView[] playChips = new TextView[3];
    private LinearLayout chipsRow, editActions;
    private HorizontalScrollView chipsScroll;
    private LinearLayout startWrap, ctrlWrap;
    private TextView startBtn, pauseBtn, stopBtn, ctrlStatus, ctrlSub;
    private ProgressBar ctrlBar;

    private int selected = -1;
    private boolean suppressName;
    private boolean resumed;
    /** 中间设置区（速度 / 播放方式 / 提示 / 途经点 / 删除操作），可收起以放大地图。 */
    private LinearLayout settingsGroup;
    private ImageView collapseBtn;
    private boolean panelCollapsed = true;
    private boolean initialCenterDone = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra("routeId");
        route = id == null ? null : Storage.route(this, id);
        if (route == null) {
            route = new Route(Storage.newId(), "未命名路线");
        }

        FrameLayout root = new FrameLayout(this);
        map = new MapView(this);
        map.setSource(Prefs.mapSource(this));
        root.addView(map, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        map.setListener(new MapView.OnMapListener() {
            @Override
            public void onMapTap(double lat, double lng) {
                onMapTapped(lat, lng);
            }

            @Override
            public void onPinTap(int index) {
                onPinTapped(index);
            }
        });

        buildTopBar(root);
        buildPanel(root);
        setContentView(root);

        if (!route.points.isEmpty()) {
            Place c = route.points.get(route.points.size() / 2);
            map.setView(c.lat, c.lng, 16.8f);
            initialCenterDone = true;
        } else {
            // 新建路线：落在当前模拟位置；没有模拟时落在真实位置；两者都没有才用默认城市兜底
            centerOnCurrentFix(false);
        }
        applyPanelState();
        refreshAll();
    }

    private void buildTopBar(FrameLayout root) {
        LinearLayout bar = Ui.row(this);
        bar.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 26, this));
        bar.setElevation(Ui.dpf(this, 4));
        bar.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 6), 0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52));
        lp.gravity = Gravity.TOP;
        lp.setMargins(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), 0);
        root.addView(bar, lp);

        ImageView back = Ui.iconButton(this, R.drawable.ic_arrow_back, Ui.TEXT, 22, 0);
        back.setOnClickListener(v -> finishWithSave());
        bar.addView(back);

        nameEt = new EditText(this);
        nameEt.setBackground(null);
        nameEt.setHint("路线名称");
        nameEt.setTextColor(Ui.TEXT);
        nameEt.setHintTextColor(Ui.HINT);
        nameEt.setTextSize(17);
        nameEt.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        nameEt.setSingleLine(true);
        nameEt.setImeOptions(EditorInfo.IME_ACTION_DONE);
        nameEt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(30)});
        nameEt.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        nameEt.setText(route.name);
        nameEt.setSelection(nameEt.getText().length());
        nameEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressName) return;
                route.name = s.toString();
            }
        });
        nameEt.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                nameEt.clearFocus();
                Ui.hideKeyboard(this);
                return true;
            }
            return false;
        });
        bar.addView(nameEt, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));

        ImageView done = Ui.iconButton(this, R.drawable.ic_check, Ui.GREEN, 22, 0);
        done.setContentDescription("保存并返回");
        done.setOnClickListener(v -> finishWithSave());
        bar.addView(done);
    }

    private void buildPanel(FrameLayout root) {
        LinearLayout panel = Ui.col(this);
        panel.setBackground(Ui.roundTop(Ui.SURFACE, 24, this));
        panel.setElevation(Ui.dpf(this, 12));
        panel.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 10));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        root.addView(panel, lp);

        FrameLayout handleRow = new FrameLayout(this);
        View handle = new View(this);
        handle.setBackground(Ui.round(0xFF4A4E55, 2, this));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 4));
        hlp.gravity = Gravity.CENTER;
        handleRow.addView(handle, hlp);
        collapseBtn = new ImageView(this);
        collapseBtn.setImageResource(R.drawable.ic_expand);
        collapseBtn.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.WHITE));
        collapseBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        collapseBtn.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
        collapseBtn.setBackground(Ui.borderlessRipple());
        collapseBtn.setClickable(true);
        collapseBtn.setFocusable(true);
        collapseBtn.setContentDescription("收起或展开路线设置");
        FrameLayout.LayoutParams cbLp = new FrameLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
        cbLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        handleRow.addView(collapseBtn, cbLp);
        handleRow.setOnClickListener(v -> togglePanel());
        panel.addView(handleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 32)));

        statsTv = Ui.tv(this, "", 14, Ui.TEXT2, false);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(this, 4);
        panel.addView(statsTv, stlp);

        // 可收起的设置区，地图默认露出更多空间
        settingsGroup = Ui.col(this);
        panel.addView(settingsGroup, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 速度模式
        LinearLayout speedRow = Ui.row(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 6);
        settingsGroup.addView(speedRow, slp);
        for (int i = 0; i < 3; i++) {
            final String mode = SPEED[i];
            TextView chip = Ui.chip(this, Prefs.speedLabel(mode));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(13);
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 8), Ui.dp(this, 5));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            clp.leftMargin = i == 0 ? 0 : Ui.dp(this, 6);
            clp.rightMargin = i == 2 ? 0 : Ui.dp(this, 6);
            speedRow.addView(chip, clp);
            chip.setOnClickListener(v -> {
                route.speedMode = mode;
                save();
                refreshAll();
            });
            speedChips[i] = chip;
        }

        // 播放方式
        LinearLayout playRow = Ui.row(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 4);
        settingsGroup.addView(playRow, plp);
        String[] playNames = {"单次", "循环", "往返"};
        for (int i = 0; i < 3; i++) {
            final String mode = PLAY[i];
            TextView chip = Ui.chip(this, playNames[i]);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(13);
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 8), Ui.dp(this, 5));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            clp.leftMargin = i == 0 ? 0 : Ui.dp(this, 6);
            clp.rightMargin = i == 2 ? 0 : Ui.dp(this, 6);
            playRow.addView(chip, clp);
            chip.setOnClickListener(v -> {
                route.playMode = mode;
                save();
                refreshAll();
            });
            playChips[i] = chip;
        }

        hintTv = Ui.tv(this, "", 12, Ui.TEXT3, false);
        LinearLayout.LayoutParams htlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        htlp.topMargin = Ui.dp(this, 6);
        settingsGroup.addView(hintTv, htlp);

        // 途经点横向列表
        chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cslp.topMargin = Ui.dp(this, 4);
        settingsGroup.addView(chipsScroll, cslp);
        chipsRow = Ui.row(this);
        chipsScroll.addView(chipsRow);

        editActions = Ui.row(this);
        LinearLayout.LayoutParams ealp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ealp.topMargin = Ui.dp(this, 2);
        settingsGroup.addView(editActions, ealp);
        TextView deleteBtn = Ui.textBtn(this, "删除该点", Ui.WHITE);
        deleteBtn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_delete, 0, 0, 0);
        deleteBtn.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.RED));
        deleteBtn.setCompoundDrawablePadding(Ui.dp(this, 4));
        deleteBtn.setOnClickListener(v -> {
            if (isRunningThis() || selected < 0 || selected >= route.points.size()) return;
            route.points.remove(selected);
            selected = -1;
            save();
            refreshAll();
        });
        editActions.addView(deleteBtn);
        TextView deselectBtn = Ui.textBtn(this, "取消选中", Ui.WHITE);
        deselectBtn.setOnClickListener(v -> {
            selected = -1;
            refreshAll();
        });
        editActions.addView(deselectBtn);

        // 开始按钮
        startWrap = Ui.col(this);
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swlp.topMargin = Ui.dp(this, 6);
        panel.addView(startWrap, swlp);
        startBtn = Ui.btn(this, "开始模拟", true);
        startBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46)));
        startBtn.setOnClickListener(v -> onStartClick());
        startWrap.addView(startBtn);

        // 回放控制
        ctrlWrap = Ui.col(this);
        LinearLayout.LayoutParams cwlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cwlp.topMargin = Ui.dp(this, 8);
        panel.addView(ctrlWrap, cwlp);
        ctrlStatus = Ui.tv(this, "", 14, Ui.TEXT, true);
        ctrlWrap.addView(ctrlStatus);
        ctrlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ctrlBar.setMax(1000);
        ctrlBar.setProgressTintList(ColorStateList.valueOf(Ui.BLUE));
        ctrlBar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.TRACK));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        blp.topMargin = Ui.dp(this, 8);
        ctrlWrap.addView(ctrlBar, blp);
        ctrlSub = Ui.tv(this, "", 12, Ui.TEXT2, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(this, 6);
        ctrlWrap.addView(ctrlSub, subLp);
        LinearLayout ctrlBtns = Ui.row(this);
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cblp.topMargin = Ui.dp(this, 10);
        ctrlWrap.addView(ctrlBtns, cblp);
        pauseBtn = Ui.tonal(this, "暂停", Ui.BLUE_SOFT, Ui.WHITE);
        pauseBtn.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        pauseBtn.setOnClickListener(v -> {
            if (SimState.routePaused) MockService.resume(this);
            else MockService.pause(this);
        });
        ctrlBtns.addView(pauseBtn);
        stopBtn = Ui.tonal(this, "停止", Ui.RED_SOFT, Ui.WHITE);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1);
        sblp.leftMargin = Ui.dp(this, 10);
        stopBtn.setLayoutParams(sblp);
        stopBtn.setOnClickListener(v -> MockService.stop(this));
        ctrlBtns.addView(stopBtn);
    }

    /** 让地图落到当前模拟位置（优先）或真实位置；onlyIfFix 为 true 时没有定位则不动。 */
    private void centerOnCurrentFix(boolean onlyIfFix) {
        if (SimState.hasSimPos()) {
            map.setView(SimState.lat, SimState.lng, 17.2f);
            initialCenterDone = true;
        } else if (SimState.hasReal) {
            map.setView(SimState.realLat, SimState.realLng, 17.2f);
            initialCenterDone = true;
        } else if (!onlyIfFix) {
            map.setView(39.90872, 116.39745, 15.8f);
        }
    }

    private void togglePanel() {
        panelCollapsed = !panelCollapsed;
        applyPanelState();
    }

    private void applyPanelState() {
        if (settingsGroup != null) {
            settingsGroup.setVisibility(panelCollapsed ? View.GONE : View.VISIBLE);
        }
        if (collapseBtn != null) {
            collapseBtn.setImageResource(panelCollapsed ? R.drawable.ic_expand : R.drawable.ic_compress);
        }
    }

    // ---------------- 编辑逻辑 ----------------

    private boolean isRunningThis() {
        return SimState.isRouteRunning(route.id);
    }

    private void onPinTapped(int index) {
        if (isRunningThis()) {
            Ui.snackbar(this, "模拟进行中，暂停或停止后可编辑");
            return;
        }
        selected = index;
        refreshAll();
    }

    private void onMapTapped(double lat, double lng) {
        if (isRunningThis()) {
            Ui.snackbar(this, "模拟进行中，暂停或停止后可编辑");
            return;
        }
        Ui.hideKeyboard(this);
        if (selected >= 0 && selected < route.points.size()) {
            Place p = route.points.get(selected);
            p.lat = lat;
            p.lng = lng;
            p.name = "";
            p.address = "";
            save();
            refreshAll();
            return;
        }
        if (route.points.size() >= MAX_POINTS) {
            Ui.snackbar(this, "最多支持 " + MAX_POINTS + " 个途经点");
            return;
        }
        route.points.add(new Place(Storage.newId(), "", "", lat, lng));
        save();
        refreshAll();
    }

    private void onStartClick() {
        if (SimState.mode != SimState.Mode.IDLE) {
            // 其他模拟正在运行：此按钮表现为“结束当前模拟”
            if (!isRunningThis()) {
                MockService.stop(this);
                return;
            }
        }
        if (route.points.size() < 2) {
            Ui.snackbar(this, "至少需要 2 个途经点才能开始模拟");
            return;
        }
        if (!Perms.hasLocation(this)) {
            Help.showLocationHelp(this);
            return;
        }
        if (!Perms.canMock(this)) {
            Help.showMockHelp(this);
            return;
        }
        Ui.hideKeyboard(this);
        Storage.saveRoute(this, route);
        Route snap = route.copy();
        snap.updatedAt = System.currentTimeMillis();
        MockService.startRoute(this, snap);
    }

    private void save() {
        if (route.points.isEmpty() && "未命名路线".equals(route.name)) return;
        Storage.saveRoute(this, route);
    }

    private void finishWithSave() {
        save();
        finish();
    }

    @Override
    public void onBackPressed() {
        finishWithSave();
    }

    // ---------------- 刷新 ----------------

    private String displayName() {
        String n = route.name == null ? "" : route.name.trim();
        return n.isEmpty() ? "未命名路线" : n;
    }

    private void refreshAll() {
        // 地图标记与折线
        List<MapView.Pin> pins = new ArrayList<>();
        for (int i = 0; i < route.points.size(); i++) {
            Place p = route.points.get(i);
            boolean sel = i == selected;
            pins.add(new MapView.Pin(p.lat, p.lng, sel ? 0xFF1A73E8 : Ui.PIN_RED, String.valueOf(i + 1), sel, null));
        }
        map.setPins(pins);
        map.setPath(route.points);
        boolean running = isRunningThis();
        map.setPathProgress(running && SimState.routeTotal > 0
                ? (float) (SimState.routeTravelled / SimState.routeTotal) : -1f);
        if (running) map.setSimPosition(SimState.lat, SimState.lng);
        else map.clearSimPosition();

        // 统计
        int n = route.points.size();
        if (n < 2) {
            statsTv.setText(n == 0 ? "还没有途经点 · 在地图上点按添加" : "已添加 1 个途经点 · 至少需要 2 个");
        } else {
            double dist = route.distance();
            double sec = route.durationSec(this);
            statsTv.setText(n + " 个途经点 · 全程 " + Geo.formatDistance(dist) + " · "
                    + Prefs.speedLabel(route.speedMode) + "约 " + Geo.formatDuration(sec));
        }

        for (int i = 0; i < 3; i++) {
            Ui.styleChip(speedChips[i], SPEED[i].equals(route.speedMode), this);
            Ui.styleChip(playChips[i], PLAY[i].equals(route.playMode), this);
        }

        // 提示与选中操作
        boolean editable = !running;
        if (running) {
            hintTv.setText("模拟进行中 · 暂停或停止后可继续编辑");
        } else if (selected >= 0) {
            hintTv.setText("已选中第 " + (selected + 1) + " 个点：点地图可移动它，或删除");
        } else if (n >= 2) {
            hintTv.setText("点地图继续添加途经点；点选标记后可移动或删除");
        } else {
            hintTv.setText("点地图按顺序添加途经点（至少 2 个）");
        }
        editActions.setVisibility(editable && selected >= 0 ? View.VISIBLE : View.GONE);

        // 途经点横向列表
        chipsRow.removeAllViews();
        if (n == 0) {
            chipsScroll.setVisibility(View.GONE);
        } else {
            chipsScroll.setVisibility(View.VISIBLE);
            for (int i = 0; i < n; i++) {
                Place p = route.points.get(i);
                String name = p.name == null ? "" : p.name.trim();
                String label = (i + 1) + " · " + (name.isEmpty() ? Geo.formatCoord(p.lat, p.lng) : name);
                TextView chip = Ui.chip(this, label);
                chip.setTextSize(13);
                chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 8), Ui.dp(this, 5));
                Ui.styleChip(chip, i == selected, this);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = Ui.dp(this, 6);
                final int idx = i;
                chip.setOnClickListener(v -> {
                    selected = idx;
                    map.animateTo(p.lat, p.lng, Math.max(map.zoom(), 17.0f));
                    refreshAll();
                });
                chipsRow.addView(chip, clp);
            }
        }

        // 底部按钮区
        if (running) {
            startWrap.setVisibility(View.GONE);
            ctrlWrap.setVisibility(View.VISIBLE);
        } else {
            startWrap.setVisibility(View.VISIBLE);
            ctrlWrap.setVisibility(View.GONE);
            boolean other = SimState.mode != SimState.Mode.IDLE;
            if (other) {
                startBtn.setText("结束当前模拟");
                startBtn.setTextColor(Ui.WHITE);
                startBtn.setBackground(Ui.ripple(Ui.round(Ui.BLUE_SOFT, 25, this)));
            } else {
                startBtn.setText("开始模拟");
                startBtn.setTextColor(Ui.WHITE);
                startBtn.setBackground(Ui.ripple(Ui.round(Ui.BLUE, 25, this)));
            }
            startBtn.setAlpha(n >= 2 || other ? 1f : 0.5f);
        }
        if (running) updateController();
    }

    private void updateController() {
        if (!isRunningThis()) return;
        double total = SimState.routeTotal;
        double travelled = SimState.routeTravelled;
        int prog = total > 0 ? (int) Math.round(travelled / total * 1000) : 0;
        ctrlBar.setProgress(Math.max(0, Math.min(1000, prog)));
        String state = SimState.routePaused ? "已暂停" : Geo.formatClock(SimState.elapsedMs);
        ctrlStatus.setText(Route.playLabel(route.playMode) + " · " + Prefs.speedLabel(route.speedMode)
                + " " + Geo.formatSpeedKmh(Prefs.speed(this, route.speedMode)) + " · " + state);
        double remain = Math.max(0, total - travelled);
        String sub = "已走 " + Geo.formatDistance(travelled) + " / " + Geo.formatDistance(total);
        if ("roundtrip".equals(route.playMode) && SimState.routeBackward) sub += " · 返程中";
        if (!SimState.routePaused && remain > 0.5) {
            float sp = Prefs.speed(this, route.speedMode);
            sub += " · 剩余约 " + Geo.formatDuration(remain / Math.max(0.1f, sp));
        }
        ctrlSub.setText(sub);
        pauseBtn.setText(SimState.routePaused ? "继续" : "暂停");
        map.setSimPosition(SimState.lat, SimState.lng);
        map.setPathProgress(total > 0 ? (float) (travelled / total) : -1f);
    }

    @Override
    public void onSimChanged() {
        if (!resumed) return;
        if (!initialCenterDone && route.points.isEmpty() && (SimState.hasSimPos() || SimState.hasReal)) {
            centerOnCurrentFix(true);
        }
        if (isRunningThis()) {
            boolean structural = startWrap.getVisibility() != View.GONE;
            if (structural) refreshAll();
            else updateController();
        } else if (ctrlWrap.getVisibility() == View.VISIBLE || startWrap.getVisibility() != View.VISIBLE) {
            // 本路线刚结束
            refreshAll();
        } else {
            boolean other = SimState.mode != SimState.Mode.IDLE;
            String want = other ? "结束当前模拟" : "开始模拟";
            if (!want.equals(startBtn.getText().toString())) refreshAll();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        RouteOverlay.setOwnAppVisible(true);
        SimState.addListener(this);
        if (!initialCenterDone && route.points.isEmpty()) centerOnCurrentFix(true);
        refreshAll();
    }

    @Override
    protected void onPause() {
        resumed = false;
        SimState.removeListener(this);
        save();
        RouteOverlay.setOwnAppVisible(false);
        super.onPause();
    }

    public static void open(Activity from, String routeId) {
        Intent i = new Intent(from, RouteEditorActivity.class);
        if (routeId != null) i.putExtra("routeId", routeId);
        from.startActivity(i);
    }
}
