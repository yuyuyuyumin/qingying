package dev.yingji.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** 「设置」页：运行准备（权限检查）、运动参数、地图与坐标、悬浮摇杆、关于。 */
public class SettingsTab implements MainTab, SimState.Listener {
    private static final String[] INTERVALS = {"100 ms", "200 ms", "500 ms", "1000 ms"};
    private static final int[] INTERVAL_VALUES = {100, 200, 500, 1000};

    private final MainActivity act;
    private final ScrollView scroll;
    private final LinearLayout list;
    private LinearLayout permCard;
    private TextView walkValue, runValue, cycleValue, intervalValue, altValue, accValue, mapValue, coordValue, displayCoordValue;
    private CheckBox joyCb, overlayCb, showRealCb;
    private boolean suppressJoy, suppressOverlay, suppressShowReal;
    private boolean shown;

    public SettingsTab(MainActivity act) {
        this.act = act;
        scroll = new ScrollView(act);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        list = Ui.col(act);
        list.setPadding(Ui.dp(act, 20), Ui.dp(act, 10), Ui.dp(act, 20), Ui.dp(act, 28));
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        build();
    }

    @Override
    public View view() {
        return scroll;
    }

    @Override
    public void onShow() {
        shown = true;
        SimState.addListener(this);
        refreshPerms();
        refreshValues();
        refreshJoy();
    }

    @Override
    public void onHide() {
        shown = false;
        SimState.removeListener(this);
    }

    @Override
    public void onSimChanged() {
        if (shown) refreshJoy();
    }

    // ---------------- 构建 ----------------

    private void build() {
        list.addView(Ui.tv(act, "设置", 28, Ui.TEXT, true));
        TextView sub = Ui.tv(act, "运行准备、运动参数与地图偏好", 13, Ui.TEXT2, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(act, 2);
        subLp.bottomMargin = Ui.dp(act, 14);
        list.addView(sub, subLp);
        list.addView(buildPrivacyCard());
        list.addView(buildDonateEntry());

        // 运行准备
        addSection("运行准备");
        permCard = Ui.col(act);
        permCard.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 18, act));
        list.addView(permCard);

        // 运动参数
        addSection("运动参数");
        LinearLayout moveCard = card();
        walkValue = addSettingRow(moveCard, R.drawable.ic_place, "步行速度", true, v -> editSpeed("步行速度", "walk"));
        runValue = addSettingRow(moveCard, R.drawable.ic_route, "跑步速度", true, v -> editSpeed("跑步速度", "run"));
        cycleValue = addSettingRow(moveCard, R.drawable.ic_route, "骑行速度", true, v -> editSpeed("骑行速度", "cycle"));
        intervalValue = addSettingRow(moveCard, R.drawable.ic_history, "定位更新间隔", true, v -> editInterval());
        altValue = addSettingRow(moveCard, R.drawable.ic_flag, "模拟海拔", true, v -> editNumber("模拟海拔", "m", Prefs.altitude(act), 0, 9000,
                val -> Prefs.setAltitude(act, val)));
        accValue = addSettingRow(moveCard, R.drawable.ic_my_location, "定位精度", false, v -> editNumber("定位精度", "m", Prefs.accuracy(act), 1, 200,
                val -> Prefs.setAccuracy(act, val)));
        list.addView(moveCard);

        // 地图
        addSection("地图");
        LinearLayout mapCard = card();
        mapValue = addSettingRow(mapCard, R.drawable.ic_my_location, "地图底图", false, v -> editMapSource());
        list.addView(mapCard);

        // 经纬度与位置显示
        addSection("经纬度与位置显示");
        LinearLayout coordCard = card();
        addSettingRow(coordCard, R.drawable.ic_flag, "定位经纬度（输入坐标）", true, v -> showCoordinateDialog());
        displayCoordValue = addSettingRow(coordCard, R.drawable.ic_edit, "经纬度显示 / 输入格式", true, v -> editDisplayCoordSystem());
        coordValue = addSettingRow(coordCard, R.drawable.ic_navigation, "上报给系统的坐标系", true, v -> editOutputCoordSystem());
        LinearLayout showRealRow = Ui.row(act);
        showRealRow.setPadding(Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 10), Ui.dp(act, 10));
        LinearLayout showRealCol = Ui.col(act);
        showRealCol.addView(Ui.tv(act, "同时显示原始位置与虚拟位置", 15, Ui.TEXT, false));
        TextView showRealSub = Ui.tv(act, "开启后模拟期间仍保留原始位置蓝点（仅本机参考）；关闭后只显示虚拟位置。下次开始模拟时生效。", 12, Ui.TEXT2, false);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = Ui.dp(act, 2);
        showRealCol.addView(showRealSub, srlp);
        showRealRow.addView(showRealCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        showRealCb = new CheckBox(act);
        showRealCb.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{-android.R.attr.state_checked}},
                new int[]{Ui.BLUE, 0xFFB0B4B8}));
        showRealCb.setOnCheckedChangeListener((b1, checked) -> {
            if (suppressShowReal) return;
            Prefs.setShowRealAndSim(act, checked);
            Ui.snackbar(act, checked ? "模拟期间将同时显示原始位置蓝点（下次模拟生效）" : "模拟期间只显示虚拟位置（下次模拟生效）");
        });
        showRealRow.addView(showRealCb, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        coordCard.addView(showRealRow);
        list.addView(coordCard);

        // 摇杆
        addSection("悬浮摇杆");
        LinearLayout joyCard = card();
        LinearLayout joyRow = Ui.row(act);
        joyRow.setPadding(Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 10), Ui.dp(act, 10));
        LinearLayout joyCol = Ui.col(act);
        joyCol.addView(Ui.tv(act, "悬浮摇杆", 15, Ui.TEXT, false));
        TextView joySub = Ui.tv(act, "开启后在任意界面拖动圆点控制模拟位置", 12, Ui.TEXT2, false);
        LinearLayout.LayoutParams jslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        jslp.topMargin = Ui.dp(act, 2);
        joyCol.addView(joySub, jslp);
        joyRow.addView(joyCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        joyCb = new CheckBox(act);
        joyCb.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{-android.R.attr.state_checked}},
                new int[]{Ui.BLUE, 0xFFB0B4B8}));
        joyRow.addView(joyCb, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        joyCb.setOnCheckedChangeListener((b, checked) -> onJoyToggled(checked));
        joyCard.addView(joyRow);
        // 分隔线
        View ovDivider = new View(act);
        ovDivider.setBackgroundColor(Ui.DIVIDER);
        LinearLayout.LayoutParams odlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.8f)));
        odlp.leftMargin = Ui.dp(act, 14);
        odlp.rightMargin = Ui.dp(act, 14);
        joyCard.addView(ovDivider, odlp);
        // 路线悬浮窗开关
        LinearLayout overlayRow = Ui.row(act);
        overlayRow.setPadding(Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 10), Ui.dp(act, 10));
        LinearLayout overlayCol = Ui.col(act);
        overlayCol.addView(Ui.tv(act, "路线悬浮窗", 15, Ui.TEXT, false));
        TextView overlaySub = Ui.tv(act, "路线模拟时在其他应用上层显示控制小窗，可看进度、切换速度与播放方式、暂停或停止", 12, Ui.TEXT2, false);
        LinearLayout.LayoutParams oslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oslp.topMargin = Ui.dp(act, 2);
        overlayCol.addView(overlaySub, oslp);
        overlayRow.addView(overlayCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        overlayCb = new CheckBox(act);
        overlayCb.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{-android.R.attr.state_checked}},
                new int[]{Ui.BLUE, 0xFFB0B4B8}));
        overlayRow.addView(overlayCb, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        overlayCb.setOnCheckedChangeListener((b, checked) -> onOverlayToggled(checked));
        joyCard.addView(overlayRow);
        list.addView(joyCard);

        // 关于
        addSection("关于");
        LinearLayout about = card();
        LinearLayout aboutInner = Ui.col(act);
        aboutInner.setPadding(Ui.dp(act, 16), Ui.dp(act, 14), Ui.dp(act, 16), Ui.dp(act, 14));
        LinearLayout nameRow = Ui.row(act);
        LinearLayout nameCol = Ui.col(act);
        nameCol.addView(Ui.tv(act, "轻盈 · 位置模拟", 16, Ui.TEXT, true));
        String ver = "1.0.0";
        try {
            ver = act.getPackageManager().getPackageInfo(act.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        nameCol.addView(Ui.tv(act, "版本 " + ver, 12, Ui.TEXT3, false));
        nameRow.addView(nameCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        aboutInner.addView(nameRow);
        LinearLayout updRow = Ui.row(act);
        updRow.setBackground(Ui.borderlessRipple());
        updRow.setClickable(true);
        updRow.setPadding(0, Ui.dp(act, 12), 0, Ui.dp(act, 12));
        updRow.addView(Ui.tv(act, "检查更新", 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView updChev = Ui.icon(act, R.drawable.ic_chevron_right, Ui.WHITE, 18);
        updRow.addView(updChev, new LinearLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18)));
        updRow.setOnClickListener(v -> UpdateChecker.checkManual(act));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = Ui.dp(act, 10);
        aboutInner.addView(updRow, ulp);
        String[] notes = {
                "本应用不会收集、保存或上传您的任何位置信息；定位仅在本机用于显示当前位置、辅助选点与启用模拟定位前台服务。",
                "功能参照：影梭 VirtGO（ZCShou/GoGoGo，GPL-3.0），界面与实现为本项目独立重写。",
                "地图底图：高德地图 / © OpenStreetMap contributors；地点搜索：Photon（OSM 数据）。",
                "请仅在自有设备上用于开发、测试与学习，并遵守当地法律法规及目标应用规则。"
        };
        for (String n : notes) {
            TextView t = Ui.tv(act, n, 12, Ui.TEXT2, false);
            t.setLineSpacing(Ui.dpf(act, 2), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(act, 8);
            aboutInner.addView(t, lp);
        }
        about.addView(aboutInner);
        list.addView(about);
    }

    private void addSection(String title) {
        TextView t = Ui.tv(act, title, 13, Ui.WHITE, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 18);
        lp.bottomMargin = Ui.dp(act, 8);
        list.addView(t, lp);
    }

    private LinearLayout card() {
        LinearLayout c = Ui.col(act);
        c.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 18, act));
        return c;
    }

    private TextView addSettingRow(LinearLayout card, int iconRes, String title, boolean divider, View.OnClickListener click) {
        LinearLayout row = Ui.row(act);
        row.setBackground(Ui.borderlessRipple());
        row.setClickable(true);
        row.setPadding(Ui.dp(act, 14), Ui.dp(act, 13), Ui.dp(act, 14), Ui.dp(act, 13));
        row.addView(Ui.icon(act, iconRes, Ui.TEXT2, 20));
        TextView titleTv = Ui.tv(act, title, 15, Ui.TEXT, false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tlp.leftMargin = Ui.dp(act, 14);
        row.addView(titleTv, tlp);
        TextView value = Ui.tv(act, "", 13, Ui.TEXT2, false);
        row.addView(value);
        ImageView chev = Ui.icon(act, R.drawable.ic_chevron_right, Ui.TEXT3, 18);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18));
        clp.leftMargin = Ui.dp(act, 4);
        row.addView(chev, clp);
        row.setOnClickListener(click);
        card.addView(row);
        if (divider) {
            View d = new View(act);
            d.setBackgroundColor(Ui.DIVIDER);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.8f)));
            dlp.leftMargin = Ui.dp(act, 48);
            card.addView(d, dlp);
        }
        return value;
    }

    // ---------------- 刷新 ----------------

    private void refreshPerms() {
        permCard.removeAllViews();
        boolean loc = Perms.hasLocation(act);
        boolean mock = Perms.canMock(act);
        boolean overlay = Perms.canOverlay(act);
        permCard.addView(permRow(R.drawable.ic_place, "定位权限", "显示当前位置（蓝点）并启用模拟定位服务，仅本机使用", loc, v -> {
            if (Perms.hasLocation(act)) Ui.snackbar(act, "定位权限已授权");
            else Help.showLocationHelp(act);
        }, true));
        permCard.addView(permRow(R.drawable.ic_route, "模拟位置应用", "开发者选项 → 选择模拟位置信息应用 → 轻盈", mock, v -> {
            if (Perms.canMock(act)) Ui.snackbar(act, "模拟位置应用已就绪");
            else Help.showMockHelp(act);
        }, true));
        permCard.addView(permRow(R.drawable.ic_joystick, "悬浮窗权限", "用于显示悬浮摇杆与路线悬浮窗（可选）", overlay, v -> {
            if (Perms.canOverlay(act)) Ui.snackbar(act, "悬浮窗权限已授权");
            else Help.showOverlayHelp(act);
        }, false));
    }

    private View permRow(int iconRes, String title, String sub, boolean ok, View.OnClickListener click) {
        return permRow(iconRes, title, sub, ok, click, false);
    }

    private View permRow(int iconRes, String title, String sub, boolean ok, View.OnClickListener click, boolean divider) {
        LinearLayout wrap = Ui.col(act);
        LinearLayout row = Ui.row(act);
        row.setBackground(Ui.borderlessRipple());
        row.setClickable(true);
        row.setPadding(Ui.dp(act, 14), Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12));

        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(ok ? Ui.GREEN_SOFT : Ui.SURFACE_2, 18, act));
        ImageView icon = Ui.icon(act, iconRes, ok ? Ui.GREEN : Ui.WHITE, 18);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        LinearLayout.LayoutParams iwlp = new LinearLayout.LayoutParams(Ui.dp(act, 36), Ui.dp(act, 36));
        iwlp.rightMargin = Ui.dp(act, 12);
        row.addView(iconWrap, iwlp);

        LinearLayout col = Ui.col(act);
        col.addView(Ui.tv(act, title, 15, Ui.TEXT, false));
        TextView s = Ui.tv(act, sub, 12, Ui.TEXT2, false);
        s.setMaxLines(2);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(act, 1);
        col.addView(s, slp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView badge = ok
                ? Ui.badge(act, "已就绪", Ui.GREEN_SOFT, Ui.WHITE)
                : Ui.badge(act, "待设置", Ui.AMBER_SOFT, Ui.WHITE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Ui.dp(act, 8);
        row.addView(badge, blp);
        row.setOnClickListener(click);
        wrap.addView(row);
        if (divider) {
            View d = new View(act);
            d.setBackgroundColor(Ui.DIVIDER);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(act, 0.8f)));
            dlp.leftMargin = Ui.dp(act, 62);
            wrap.addView(d, dlp);
        }
        return wrap;
    }

    private void refreshValues() {
        walkValue.setText(String.format(Locale.US, "%.1f km/h", Prefs.speed(act, "walk") * 3.6f));
        runValue.setText(String.format(Locale.US, "%.1f km/h", Prefs.speed(act, "run") * 3.6f));
        cycleValue.setText(String.format(Locale.US, "%.1f km/h", Prefs.speed(act, "cycle") * 3.6f));
        intervalValue.setText(Prefs.intervalMs(act) + " ms");
        altValue.setText(String.format(Locale.US, "%.0f m", Prefs.altitude(act)));
        accValue.setText(String.format(Locale.US, "%.0f m", Prefs.accuracy(act)));
        mapValue.setText("amap".equals(Prefs.mapSource(act)) ? "高德地图" : "OpenStreetMap");
        coordValue.setText(Geo.coordSystemName(Prefs.outputCoord(act)));
        displayCoordValue.setText(Geo.coordSystemName(Prefs.displayCoord(act)));
        suppressShowReal = true;
        showRealCb.setChecked(Prefs.showRealAndSim(act));
        suppressShowReal = false;
    }

    /** 捐赠开发者入口卡片。 */
    private View buildDonateEntry() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.ripple(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 18, act)));
        card.setClickable(true);
        card.setFocusable(true);
        card.setPadding(Ui.dp(act, 14), Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 14));

        LinearLayout row = Ui.row(act);
        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(0xFF432B29, 21, act));
        ImageView icon = Ui.icon(act, R.drawable.ic_favorite, Ui.RED, 20);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        LinearLayout.LayoutParams iwlp = new LinearLayout.LayoutParams(Ui.dp(act, 42), Ui.dp(act, 42));
        iwlp.rightMargin = Ui.dp(act, 12);
        row.addView(iconWrap, iwlp);

        LinearLayout col = Ui.col(act);
        LinearLayout titleRow = Ui.row(act);
        titleRow.addView(Ui.tv(act, "捐赠开发者", 16, Ui.WHITE, true));
        long dt = Prefs.donateTime(act);
        if (dt > 0) {
            TextView badge = Ui.badge(act, "已支持 ¥" + Prefs.donateAmount(act), Ui.GREEN_SOFT, Ui.WHITE);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = Ui.dp(act, 8);
            titleRow.addView(badge, blp);
        }
        col.addView(titleRow);
        TextView subTv = Ui.tv(act, dt > 0
                ? "谢谢你的支持。如果愿意，也可以再请我喝杯奶茶，心意随意。"
                : "我是一名学生，课余维护不易。如果轻盈帮到了你，可以请我喝杯奶茶。", 12, Ui.WHITE, false);
        subTv.setMaxLines(2);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(act, 2);
        col.addView(subTv, slp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        ImageView chev = Ui.icon(act, R.drawable.ic_chevron_right, Ui.WHITE, 18);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18));
        clp.leftMargin = Ui.dp(act, 4);
        row.addView(chev, clp);
        card.addView(row);
        card.setOnClickListener(v -> {
            try {
                act.startActivity(new Intent(act, DonateActivity.class));
            } catch (Exception ignored) {
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 12);
        card.setLayoutParams(lp);
        return card;
    }

    /** “不会获取任何位置信息”声明卡片。 */
    private View buildPrivacyCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(Ui.BLUE_SOFT, 0xFF3A5A80, 1, 18, act));
        card.setPadding(Ui.dp(act, 16), Ui.dp(act, 14), Ui.dp(act, 16), Ui.dp(act, 14));

        LinearLayout titleRow = Ui.row(act);
        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(0xFF3A5A80, 16, act));
        ImageView icon = Ui.icon(act, R.drawable.ic_place, Ui.WHITE, 18);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 18), Ui.dp(act, 18));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        LinearLayout.LayoutParams iwlp = new LinearLayout.LayoutParams(Ui.dp(act, 32), Ui.dp(act, 32));
        iwlp.rightMargin = Ui.dp(act, 10);
        titleRow.addView(iconWrap, iwlp);
        titleRow.addView(Ui.tv(act, "位置信息声明", 15, Ui.WHITE, true));
        card.addView(titleRow);

        TextView lead = Ui.tv(act, "本应用不会收集、保存或上传您的任何位置信息。", 14, Ui.WHITE, true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.dp(act, 10);
        card.addView(lead, llp);

        String[] items = {
                "定位权限仅在本机使用：在地图上显示你的当前位置（蓝色圆点）、辅助选点，并启用系统“模拟定位”前台服务",
                "位置数据不落盘、不上传：应用不包含第三方定位或统计 SDK，不采集设备标识，不会把位置发送到任何服务器",
                "模拟坐标来自你在地图上的选点、搜索、路线编辑或当前定位，仅通过系统“模拟位置”接口写入系统"
        };
        for (String it : items) {
            TextView t = Ui.tv(act, "·  " + it, 12, Ui.WHITE, false);
            t.setLineSpacing(Ui.dpf(act, 2), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(act, 6);
            card.addView(t, lp);
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(act, 12);
        card.setLayoutParams(clp);
        return card;
    }

    private void refreshJoy() {
        suppressJoy = true;
        joyCb.setChecked(SimState.mode == SimState.Mode.JOYSTICK);
        suppressJoy = false;
        suppressOverlay = true;
        overlayCb.setChecked(Prefs.routeOverlay(act));
        suppressOverlay = false;
    }

    private void onOverlayToggled(boolean checked) {
        if (suppressOverlay) return;
        if (checked) {
            if (!Perms.canOverlay(act)) {
                refreshJoy();
                Help.showOverlayHelp(act);
                return;
            }
            Prefs.setRouteOverlay(act, true);
            if (SimState.mode == SimState.Mode.ROUTE) {
                RouteOverlay.show(act);
                Ui.snackbar(act, "路线悬浮窗已开启，离开本应用后显示");
            } else {
                Ui.snackbar(act, "已开启，下次开始路线模拟时生效");
            }
        } else {
            Prefs.setRouteOverlay(act, false);
            RouteOverlay.hideStatic();
        }
    }

    // ---------------- 交互 ----------------

    private void onJoyToggled(boolean checked) {
        if (suppressJoy) return;
        if (checked) {
            if (!Perms.canOverlay(act)) {
                refreshJoy();
                Help.showOverlayHelp(act);
                return;
            }
            if (!Perms.hasLocation(act)) {
                refreshJoy();
                Help.showLocationHelp(act);
                return;
            }
            if (!Perms.canMock(act)) {
                refreshJoy();
                Help.showMockHelp(act);
                return;
            }
            MockService.startJoystick(act);
        } else {
            if (SimState.mode == SimState.Mode.JOYSTICK) MockService.stop(act);
        }
    }

    private EditText dialogInput(String text, boolean decimal) {
        EditText et = new EditText(act);
        et.setText(text);
        et.setSelection(et.getText().length());
        et.setSingleLine(true);
        et.setTextColor(Ui.TEXT);
        et.setInputType(decimal ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                : InputType.TYPE_CLASS_NUMBER);
        return et;
    }

    private FrameLayout dialogWrap(View v) {
        FrameLayout wrap = new FrameLayout(act);
        wrap.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
        wrap.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void editSpeed(String title, String mode) {
        float kmh = Prefs.speed(act, mode) * 3.6f;
        EditText et = dialogInput(String.format(Locale.US, "%.1f", kmh), true);
        new AlertDialog.Builder(act)
                .setTitle(title + "（km/h）")
                .setView(dialogWrap(et))
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        float v = Float.parseFloat(et.getText().toString().trim());
                        if (v < 0.5f || v > 120f) {
                            Ui.snackbar(act, "请输入 0.5 ~ 120 之间的速度");
                            return;
                        }
                        Prefs.setSpeed(act, mode, v / 3.6f);
                        refreshValues();
                    } catch (Exception e) {
                        Ui.snackbar(act, "请输入有效的数字");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editNumber(String title, String unit, float current, float min, float max, java.util.function.Consumer<Float> apply) {
        EditText et = dialogInput(String.format(Locale.US, "%.0f", current), true);
        new AlertDialog.Builder(act)
                .setTitle(title + "（" + unit + "）")
                .setView(dialogWrap(et))
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        float v = Float.parseFloat(et.getText().toString().trim());
                        if (v < min || v > max) {
                            Ui.snackbar(act, "请输入 " + (int) min + " ~ " + (int) max + " 之间的数值");
                            return;
                        }
                        apply.accept(v);
                        refreshValues();
                    } catch (Exception e) {
                        Ui.snackbar(act, "请输入有效的数字");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editInterval() {
        int cur = Prefs.intervalMs(act);
        int checked = 1;
        for (int i = 0; i < INTERVAL_VALUES.length; i++) if (INTERVAL_VALUES[i] == cur) checked = i;
        new AlertDialog.Builder(act)
                .setTitle("定位更新间隔")
                .setSingleChoiceItems(INTERVALS, checked, (d, which) -> {
                    Prefs.setIntervalMs(act, INTERVAL_VALUES[which]);
                    refreshValues();
                    d.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editMapSource() {
        boolean amap = "amap".equals(Prefs.mapSource(act));
        new AlertDialog.Builder(act)
                .setTitle("地图底图")
                .setSingleChoiceItems(new String[]{"高德地图（国内加载快，推荐）", "OpenStreetMap（需可访问海外网络）"},
                        amap ? 0 : 1, (d, which) -> {
                            Prefs.setMapSource(act, which == 0 ? "amap" : "osm");
                            refreshValues();
                            d.dismiss();
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editDisplayCoordSystem() {
        String cur = Prefs.displayCoord(act);
        String[] keys = {"wgs84", "gcj02", "bd09"};
        int checked = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(cur)) checked = i;
        new AlertDialog.Builder(act)
                .setTitle("经纬度显示 / 输入格式")
                .setSingleChoiceItems(new String[]{"WGS-84（GPS 原始坐标）", "GCJ-02（高德 / 腾讯地图）", "BD-09（百度地图）"},
                        checked, (d, which) -> {
                            Prefs.setDisplayCoord(act, keys[which]);
                            refreshValues();
                            Ui.snackbar(act, "已切换为 " + Geo.coordSystemName(keys[which]) + "，内部仍按 WGS-84 计算");
                            d.dismiss();
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editOutputCoordSystem() {
        String cur = Prefs.outputCoord(act);
        String[] keys = {"wgs84", "gcj02", "bd09"};
        int checked = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(cur)) checked = i;
        new AlertDialog.Builder(act)
                .setTitle("上报给系统的坐标系")
                .setSingleChoiceItems(new String[]{"WGS-84（国际标准，推荐）", "GCJ-02（国测局坐标）", "BD-09（百度坐标）"},
                        checked, (d, which) -> {
                            Prefs.setOutputCoord(act, keys[which]);
                            refreshValues();
                            d.dismiss();
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private EditText coordinateInput(String hint) {
        EditText et = new EditText(act);
        et.setHint(hint);
        et.setHintTextColor(Ui.HINT);
        et.setTextColor(Ui.TEXT);
        et.setSingleLine(true);
        et.setTextSize(15);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return et;
    }

    /** 解析两个输入框：支持分别填纬度/经度，也支持把“lat, lng”整段粘贴到任一栏；按当前显示格式转 WGS-84。 */
    private double[] parseCoordinateInputs(EditText latEt, EditText lngEt, String sys) {
        String a = latEt.getText().toString().trim();
        String b = lngEt.getText().toString().trim();
        double lat, lng;
        if (a.isEmpty() || b.isEmpty()) {
            String one = a.isEmpty() ? b : a;
            double[] pair = Geo.parseCoordinate(one);
            if (pair == null) return null;
            lat = pair[0];
            lng = pair[1];
        } else {
            try {
                lat = Double.parseDouble(a);
                lng = Double.parseDouble(b);
            } catch (Exception e) {
                return null;
            }
            if (Math.abs(lat) > 90 && Math.abs(lng) <= 90 && Math.abs(lat) <= 180) {
                double t = lat;
                lat = lng;
                lng = t;
            }
        }
        if (Math.abs(lat) > 90 || Math.abs(lng) > 180) return null;
        return Geo.toWgs(lat, lng, sys);
    }

    private void showCoordinateDialog() {
        final String sys = Prefs.displayCoord(act);
        final String name = Geo.coordSystemName(sys);
        LinearLayout box = Ui.col(act);
        box.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
        TextView tip = Ui.tv(act, "按当前格式 " + name + " 输入纬度、经度；也可把“纬度, 经度”整段粘贴到任一栏。", 12, Ui.TEXT2, false);
        tip.setLineSpacing(Ui.dpf(act, 2), 1f);
        box.addView(tip);
        final EditText latEt = coordinateInput("纬度，如 40.712742");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.topMargin = Ui.dp(act, 10);
        box.addView(latEt, lp1);
        final EditText lngEt = coordinateInput("经度，如 -74.013382");
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = Ui.dp(act, 8);
        box.addView(lngEt, lp2);
        final AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("定位经纬度（" + name + "）")
                .setView(box)
                .setPositiveButton("定位到地图", null)
                .setNeutralButton("定位并开始模拟", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.setOnShowListener(d -> {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                double[] wgs = parseCoordinateInputs(latEt, lngEt, sys);
                if (wgs == null) {
                    Ui.snackbar(act, "请输入有效的经纬度（纬度 -90~90，经度 -180~180）");
                    return;
                }
                dlg.dismiss();
                Ui.hideKeyboard(act);
                act.openLocation(new Place(Storage.newId(), "自定义坐标", "", wgs[0], wgs[1]));
            });
            dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                double[] wgs = parseCoordinateInputs(latEt, lngEt, sys);
                if (wgs == null) {
                    Ui.snackbar(act, "请输入有效的经纬度（纬度 -90~90，经度 -180~180）");
                    return;
                }
                if (!Perms.hasLocation(act)) {
                    Help.showLocationHelp(act);
                    return;
                }
                if (!Perms.canMock(act)) {
                    Help.showMockHelp(act);
                    return;
                }
                dlg.dismiss();
                Ui.hideKeyboard(act);
                act.openLocation(new Place(Storage.newId(), "自定义坐标", "", wgs[0], wgs[1]));
                MockService.startLocation(act, wgs[0], wgs[1]);
            });
        });
        dlg.show();
    }
}
