package dev.yingji.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

/** 「位置」页：地图选点 / 搜索 / 坐标输入 / 定点模拟控制 / 收藏。 */
public class LocationTab implements MainTab, SimState.Listener {
    private final MainActivity act;
    private final FrameLayout root;
    private final MapView map;
    private EditText searchEt;
    private ProgressBar searchSpin;
    private TextView titleTv, addrTv, coordTv, statusTv, extraTv, mainBtn, stopBtn;
    private LinearLayout realRow;
    private TextView realTv, simTipTv;
    private View statusDot;
    private LinearLayout statusRow;
    private ImageView favBtn;

    private Place sel;
    private boolean reverseLoading;
    private int reverseToken = 0;
    private boolean shown;
    private boolean searching;
    private LocationManager lm;
    private LocationListener locListener;
    private boolean locUpdates;
    private boolean autoCentered;

    public LocationTab(MainActivity act) {
        this.act = act;
        root = new FrameLayout(act);
        map = new MapView(act);
        map.setSource(Prefs.mapSource(act));
        if (SimState.hasSimPos()) map.setView(SimState.lat, SimState.lng, 17.2f);
        else map.setView(39.90872, 116.39745, 15.6f);
        map.setListener(new MapView.OnMapListener() {
            @Override
            public void onMapTap(double lat, double lng) {
                onMapPicked(lat, lng);
            }
        });
        root.addView(map, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildSearchBar();
        buildLocateButton();
        buildBottomCard();
        refresh();
    }

    @Override
    public View view() {
        return root;
    }

    // ---------------- 界面构建 ----------------

    private void buildSearchBar() {
        LinearLayout pill = Ui.row(act);
        pill.setBackground(Ui.ripple(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 25, act)));
        pill.setElevation(Ui.dpf(act, 4));
        pill.setPadding(Ui.dp(act, 16), 0, Ui.dp(act, 8), 0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 50));
        lp.gravity = Gravity.TOP;
        lp.setMargins(Ui.dp(act, 12), Ui.dp(act, 10), Ui.dp(act, 12), 0);
        root.addView(pill, lp);

        pill.addView(Ui.icon(act, R.drawable.ic_search, Ui.TEXT2, 20));

        searchEt = new EditText(act);
        searchEt.setHint("搜索地点");
        searchEt.setHintTextColor(Ui.HINT);
        searchEt.setTextColor(Ui.TEXT);
        searchEt.setTextSize(15);
        searchEt.setSingleLine(true);
        searchEt.setBackground(null);
        searchEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT);
        searchEt.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchEt.setPadding(Ui.dp(act, 10), 0, Ui.dp(act, 4), 0);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        pill.addView(searchEt, elp);
        searchEt.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch();
                return true;
            }
            return false;
        });
        searchEt.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) Ui.hideKeyboard(act);
        });

        searchSpin = new ProgressBar(act);
        searchSpin.setIndeterminate(true);
        searchSpin.setIndeterminateTintList(ColorStateList.valueOf(Ui.BLUE));
        searchSpin.setVisibility(View.GONE);
        pill.addView(searchSpin, new LinearLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20)));
    }

    private void buildLocateButton() {
        FrameLayout btn = Ui.circleButton(act, R.drawable.ic_my_location, Ui.BLUE, Ui.SURFACE_2, 48, 24, v -> onLocateClick());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48));
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.setMargins(0, Ui.dp(act, 74), Ui.dp(act, 14), 0);
        root.addView(btn, lp);
    }

    private void onLocateClick() {
        if (!Perms.hasLocation(act)) {
            Help.showLocationHelp(act);
            return;
        }
        if (SimState.hasReal) {
            map.animateTo(SimState.realLat, SimState.realLng, Math.max(map.zoom(), 17.2f));
            if (sel == null && !SimState.isRunning()) {
                Place p = new Place(Storage.newId(), "我的位置", "", SimState.realLat, SimState.realLng);
                selectPlace(p, false);
                reverseGeocode(p);
            }
            return;
        }
        startRealLocation();
        Ui.snackbar(act, "正在获取当前位置，请稍候…");
    }

    private void buildBottomCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 22, act));
        card.setElevation(Ui.dpf(act, 6));
        card.setPadding(Ui.dp(act, 16), Ui.dp(act, 16), Ui.dp(act, 12), Ui.dp(act, 14));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(Ui.dp(act, 12), 0, Ui.dp(act, 12), Ui.dp(act, 12));
        root.addView(card, lp);

        // 第一行：图标 + 名称 / 地址 / 坐标
        LinearLayout infoRow = Ui.row(act);
        infoRow.setGravity(Gravity.TOP);
        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(Ui.BLUE_SOFT, 19, act));
        ImageView pin = Ui.icon(act, R.drawable.ic_place, Ui.BLUE, 22);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 22), Ui.dp(act, 22));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(pin, ilp);
        LinearLayout.LayoutParams iwlp = new LinearLayout.LayoutParams(Ui.dp(act, 38), Ui.dp(act, 38));
        iwlp.rightMargin = Ui.dp(act, 12);
        iwlp.topMargin = Ui.dp(act, 1);
        infoRow.addView(iconWrap, iwlp);

        LinearLayout textCol = Ui.col(act);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        infoRow.addView(textCol, tclp);

        titleTv = Ui.tv(act, "选择模拟位置", 17, Ui.TEXT, true);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textCol.addView(titleTv);

        addrTv = Ui.tv(act, "", 13, Ui.TEXT2, false);
        addrTv.setMaxLines(2);
        addrTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(act, 2);
        textCol.addView(addrTv, alp);

        coordTv = Ui.tv(act, "", 12, Ui.TEXT3, false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(act, 2);
        textCol.addView(coordTv, clp);
        card.addView(infoRow);

        // 状态行
        statusRow = Ui.row(act);
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srp.topMargin = Ui.dp(act, 12);
        statusRow.setLayoutParams(srp);
        statusDot = new View(act);
        statusDot.setBackground(Ui.round(Ui.GREEN_BRIGHT, 4, act));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(act, 8), Ui.dp(act, 8));
        dlp.rightMargin = Ui.dp(act, 8);
        statusRow.addView(statusDot, dlp);
        statusTv = Ui.tv(act, "", 13, Ui.WHITE, true);
        statusRow.addView(statusTv);
        extraTv = Ui.tv(act, "", 12, Ui.TEXT2, false);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        etlp.leftMargin = Ui.dp(act, 10);
        extraTv.setGravity(Gravity.END);
        statusRow.addView(extraTv, etlp);
        card.addView(statusRow);

        // 真实位置说明行（仅在未模拟时显示，与地图蓝点对应）
        realRow = Ui.row(act);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(act, 10);
        realRow.setLayoutParams(rlp);
        View realDot = new View(act);
        realDot.setBackground(Ui.round(0xFF1A73E8, 4, act));
        LinearLayout.LayoutParams rdlp = new LinearLayout.LayoutParams(Ui.dp(act, 8), Ui.dp(act, 8));
        rdlp.rightMargin = Ui.dp(act, 8);
        realRow.addView(realDot, rdlp);
        realTv = Ui.tv(act, "", 12, Ui.WHITE, false);
        realRow.addView(realTv);
        card.addView(realRow);

        // 模拟中提示（说明其他应用读取到的即为此模拟坐标）
        simTipTv = Ui.tv(act, "", 12, Ui.WHITE, false);
        LinearLayout.LayoutParams stlp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp2.topMargin = Ui.dp(act, 8);
        simTipTv.setLayoutParams(stlp2);
        card.addView(simTipTv);

        // 按钮行
        LinearLayout btnRow = Ui.row(act);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brp.topMargin = Ui.dp(act, 12);
        btnRow.setLayoutParams(brp);

        mainBtn = Ui.btn(act, "开始模拟", true);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1);
        btnRow.addView(mainBtn, mlp);
        mainBtn.setOnClickListener(v -> onMainClick());

        stopBtn = Ui.btn(act, "停止模拟", true);
        stopBtn.setBackground(Ui.ripple(Ui.round(Ui.BLUE, 24, act)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1);
        slp.leftMargin = Ui.dp(act, 8);
        btnRow.addView(stopBtn, slp);
        stopBtn.setOnClickListener(v -> MockService.stop(act));

        favBtn = Ui.iconButton(act, R.drawable.ic_star, Ui.TEXT3, 22, 0);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(Ui.dp(act, 44), Ui.dp(act, 44));
        flp.leftMargin = Ui.dp(act, 4);
        btnRow.addView(favBtn, flp);
        favBtn.setOnClickListener(v -> onFavClick());
        card.addView(btnRow);
    }

    // ---------------- 交互 ----------------

    private void onMainClick() {
        if (!Perms.hasLocation(act)) {
            Help.showLocationHelp(act);
            return;
        }
        if (!Perms.canMock(act)) {
            Help.showMockHelp(act);
            return;
        }
        if (sel == null) {
            Ui.snackbar(act, "请先在地图上选择一个位置");
            return;
        }
        Ui.hideKeyboard(act);
        MockService.startLocation(act, sel.lat, sel.lng);
    }

    private void onFavClick() {
        if (sel == null) {
            Ui.snackbar(act, "先在地图上选择一个位置，再收藏");
            return;
        }
        if (Storage.isFavorite(act, sel.lat, sel.lng)) {
            Ui.snackbar(act, "该位置已在收藏中");
            return;
        }
        EditText et = new EditText(act);
        et.setHint("地点名称");
        et.setTextColor(Ui.TEXT);
        et.setHintTextColor(Ui.HINT);
        et.setSingleLine(true);
        String defaultName = sel.name;
        if ("地图选点".equals(defaultName) || "自定义坐标".equals(defaultName)) defaultName = "";
        et.setText(defaultName);
        et.setSelection(et.getText().length());
        FrameLayout wrap = new FrameLayout(act);
        wrap.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
        wrap.addView(et, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(act)
                .setTitle("收藏地点")
                .setView(wrap)
                .setPositiveButton("收藏", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) name = sel.name.isEmpty() ? "未命名地点" : sel.name;
                    Storage.saveFavorite(act, new Place(Storage.newId(), name, sel.address, sel.lat, sel.lng));
                    Ui.snackbar(act, "已收藏，可在「收藏」中查看");
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void onMapPicked(double lat, double lng) {
        Ui.hideKeyboard(act);
        Place p = new Place(Storage.newId(), "地图选点", "", lat, lng);
        selectPlace(p, false);
        reverseGeocode(p);
    }

    /** 设置页输入经纬度 / 历史记录跳转：选中并可选逆地理编码。 */
    public void locateTo(Place p, boolean doReverse) {
        reverseToken++;
        selectPlace(p, true);
        if (doReverse) reverseGeocode(p);
    }

    /** 供其他页面调用：定位到某个已选地点。 */
    public void selectPlace(Place p, boolean center) {
        sel = p;
        reverseLoading = false;
        map.setPins(Collections.singletonList(new MapView.Pin(p.lat, p.lng, Ui.PIN_RED, null, false, null)));
        if (center) map.animateTo(p.lat, p.lng, Math.max(map.zoom(), 16.8f));
        refresh();
    }

    private void reverseGeocode(Place p) {
        final int token = ++reverseToken;
        reverseLoading = true;
        Net.reverse(p.lat, p.lng, new Net.Cb<Net.SearchResult>() {
            @Override
            public void ok(Net.SearchResult value) {
                if (token != reverseToken || sel != p) return;
                reverseLoading = false;
                if (value != null) {
                    if (value.name != null && !value.name.isEmpty() && !"我的位置".equals(p.name)) {
                        p.name = value.name;
                    }
                    if (value.address != null && !value.address.isEmpty()) p.address = value.address;
                }
                refresh();
            }

            @Override
            public void fail(String message) {
                if (token != reverseToken || sel != p) return;
                reverseLoading = false;
                refresh();
            }
        });
    }

    private void doSearch() {
        String q = searchEt.getText().toString().trim();
        if (q.isEmpty()) return;
        if (searching) return;
        searching = true;
        searchSpin.setVisibility(View.VISIBLE);
        Ui.hideKeyboard(act);
        Net.search(q, new Net.Cb<List<Net.SearchResult>>() {
            @Override
            public void ok(List<Net.SearchResult> list) {
                searching = false;
                searchSpin.setVisibility(View.GONE);
                if (list == null || list.isEmpty()) {
                    Ui.snackbar(act, "未找到「" + q + "」，可换关键词或直接输入坐标");
                    return;
                }
                showResults(list);
            }

            @Override
            public void fail(String message) {
                searching = false;
                searchSpin.setVisibility(View.GONE);
                Ui.snackbar(act, message);
            }
        });
    }

    private void showResults(List<Net.SearchResult> list) {
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Net.SearchResult r = list.get(i);
            String sub = r.address == null || r.address.isEmpty() ? Geo.formatCoord(r.lat, r.lng) : r.address;
            items[i] = r.name + "\n" + sub;
        }
        new AlertDialog.Builder(act)
                .setTitle("选择地点")
                .setItems(items, (d, which) -> {
                    Net.SearchResult r = list.get(which);
                    reverseToken++;
                    Place p = new Place(Storage.newId(), r.name, r.address, r.lat, r.lng);
                    selectPlace(p, true);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 真实位置（仅本机显示，不存储、不上传） ----------------

    private void startRealLocation() {
        if (!Perms.hasLocation(act)) return;
        if (lm == null) lm = (LocationManager) act.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return;
        if (locListener == null) {
            locListener = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    onRealLocation(location);
                }
            };
        }
        if (locUpdates) return;
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused"}) {
            try {
                Location last = lm.getLastKnownLocation(p);
                if (last != null) onRealLocation(last);
                lm.requestLocationUpdates(p, 2000L, 0f, locListener, Looper.getMainLooper());
            } catch (Throwable ignored) {
            }
        }
        locUpdates = true;
    }

    private void onRealLocation(Location location) {
        if (location == null) return;
        boolean simulating = SimState.isRunning();
        if (simulating) {
            // 模拟期间：gps/network 返回的是本应用写的模拟值，忽略；
            // 仅当开启“同时显示原始位置”且本次模拟保留 fused 为真实源时，fused 回调才是真实位置
            boolean fusedReal = Prefs.showRealAndSim(act) && SimState.realFusedAvailable
                    && "fused".equals(location.getProvider());
            if (!fusedReal) return;
        }
        float acc = location.hasAccuracy() ? location.getAccuracy() : 9999f;
        long now = System.currentTimeMillis();
        long fixTime = location.getTime() > 0 ? location.getTime() : now;
        long age = Math.max(0, now - fixTime);
        if (SimState.hasReal) {
            float curAcc = SimState.realAccuracy > 0 ? SimState.realAccuracy : 9999f;
            long curAge = now - SimState.realFixTime;
            // 明显更粗的定位（如基站/WiFi 粗定位）在已有较准定位时丢弃，避免蓝点乱跳
            if (acc > Math.max(60f, curAcc * 2.5f) && curAge < 90000 && age < 60000) return;
            if (age > 180000 && curAge < age) return;
        }
        SimState.realLat = location.getLatitude();
        SimState.realLng = location.getLongitude();
        SimState.realAccuracy = acc;
        SimState.realFixTime = fixTime;
        SimState.hasReal = true;
        if (!simulating) map.setRealPosition(SimState.realLat, SimState.realLng);
        if (!simulating && !autoCentered && shown && sel == null) {
            autoCentered = true;
            Place p = new Place(Storage.newId(), "我的位置", "", SimState.realLat, SimState.realLng);
            selectPlace(p, false);
            map.animateTo(p.lat, p.lng, 17.2f);
            reverseGeocode(p);
        }
        if (shown) {
            refresh();
            SimState.notifyChanged();
        }
    }

    /** 按「经纬度显示/输入格式」设置输出坐标文案。 */
    private String displayCoordText(double lat, double lng) {
        String sys = Prefs.displayCoord(act);
        double[] p = Geo.fromWgs(lat, lng, sys);
        return Geo.coordSystemName(sys) + "  " + Geo.formatCoord(p[0], p[1]);
    }

    private String shortDisplayCoord(double lat, double lng) {
        String sys = Prefs.displayCoord(act);
        double[] p = Geo.fromWgs(lat, lng, sys);
        return Geo.formatCoord(p[0], p[1]);
    }

    private String realSummary() {
        float a = SimState.realAccuracy;
        String acc = (a > 0 && a < 5000 ? "±" + Math.round(a) + " m · " : "");
        return "原始位置（蓝点）· " + acc + displayCoordText(SimState.realLat, SimState.realLng);
    }

    private void stopRealLocation() {
        if (lm != null && locListener != null && locUpdates) {
            try {
                lm.removeUpdates(locListener);
            } catch (Throwable ignored) {
            }
        }
        locUpdates = false;
    }

    // ---------------- 状态刷新 ----------------

    private void styleMain(boolean filled, String text) {
        mainBtn.setText(text);
        mainBtn.setTextColor(Ui.WHITE);
        mainBtn.setBackground(Ui.ripple(Ui.round(filled ? Ui.BLUE : Ui.BLUE_SOFT, 24, act)));
    }

    private void refresh() {
        // 选中地点信息
        if (sel != null) {
            titleTv.setText(sel.name);
            String addr;
            if (sel.address != null && !sel.address.isEmpty()) addr = sel.address;
            else if (reverseLoading) addr = "正在获取地址…";
            else addr = "暂无详细地址";
            addrTv.setText(addr);
            addrTv.setVisibility(View.VISIBLE);
            coordTv.setText(displayCoordText(sel.lat, sel.lng));
            coordTv.setVisibility(View.VISIBLE);
        } else {
            titleTv.setText("选择模拟位置");
            addrTv.setText("点击地图选点或使用上方搜索；经纬度可在「设置 → 定位经纬度」输入");
            addrTv.setVisibility(View.VISIBLE);
            coordTv.setVisibility(View.GONE);
        }

        boolean fav = sel != null && Storage.isFavorite(act, sel.lat, sel.lng);
        favBtn.setImageTintList(ColorStateList.valueOf(fav ? 0xFFF9AB00 : Ui.TEXT3));

        SimState.Mode mode = SimState.mode;
        if (mode == SimState.Mode.IDLE) {
            statusRow.setVisibility(View.GONE);
            simTipTv.setVisibility(View.GONE);
            mainBtn.setVisibility(View.VISIBLE);
            styleMain(true, "开始模拟");
            mainBtn.setAlpha(sel == null ? 0.45f : 1f);
            stopBtn.setVisibility(View.GONE);
            map.clearSimPosition();
            // 空闲时显示原始位置蓝点与实时坐标
            if (SimState.hasReal) {
                realRow.setVisibility(View.VISIBLE);
                realTv.setText(realSummary());
                map.setRealPosition(SimState.realLat, SimState.realLng);
            } else {
                realRow.setVisibility(View.GONE);
                map.clearRealPosition();
            }
        } else {
            // 模拟期间：是否同时显示原始位置蓝点由设置开关控制（默认开启）
            boolean showReal = Prefs.showRealAndSim(act) && SimState.hasReal && SimState.realFusedAvailable;
            if (showReal) {
                realRow.setVisibility(View.VISIBLE);
                realTv.setText(realSummary());
                map.setRealPosition(SimState.realLat, SimState.realLng);
            } else {
                realRow.setVisibility(View.GONE);
                map.clearRealPosition();
            }
            map.setSimPosition(SimState.lat, SimState.lng);
            simTipTv.setVisibility(View.VISIBLE);
            statusRow.setVisibility(View.VISIBLE);
            if (mode == SimState.Mode.LOCATION) {
                statusTv.setText("正在模拟位置 · " + Geo.formatClock(SimState.elapsedMs));
                extraTv.setText(shortDisplayCoord(SimState.lat, SimState.lng));
                simTipTv.setText(showReal
                        ? "其他应用读取到的定位即为此模拟坐标；蓝点为原始位置，仅本机显示"
                        : "其他应用读取到的定位即为此模拟坐标；原始蓝点已隐藏");
                boolean differs = sel != null && Geo.distance(sel.lat, sel.lng, SimState.lat, SimState.lng) > 1.5;
                if (differs) {
                    mainBtn.setVisibility(View.VISIBLE);
                    styleMain(false, "移到此处");
                    mainBtn.setAlpha(1f);
                } else {
                    mainBtn.setVisibility(View.GONE);
                }
                stopBtn.setVisibility(View.VISIBLE);
            } else if (mode == SimState.Mode.ROUTE) {
                double pct = SimState.routeTotal > 0 ? SimState.routeTravelled / SimState.routeTotal * 100 : 0;
                statusTv.setText("路线「" + (SimState.routeName == null ? "未命名" : SimState.routeName) + "」模拟中 · "
                        + String.format(java.util.Locale.US, "%.0f%%", pct));
                extraTv.setText(SimState.routePaused ? "已暂停" : Geo.formatClock(SimState.elapsedMs));
                simTipTv.setText(showReal
                        ? "路线移动中 · 其他应用读取到的即为此模拟坐标；蓝点为原始位置，仅本机显示"
                        : "路线移动中 · 其他应用读取到的即为此模拟坐标");
                mainBtn.setVisibility(View.GONE);
                stopBtn.setVisibility(View.VISIBLE);
            } else {
                statusTv.setText("摇杆控制中 · " + Geo.formatClock(SimState.elapsedMs));
                extraTv.setText(Geo.formatSpeedKmh(SimState.speed));
                simTipTv.setText(showReal
                        ? "摇杆移动中 · 其他应用读取到的即为此模拟坐标；蓝点为原始位置，仅本机显示"
                        : "摇杆移动中 · 其他应用读取到的即为此模拟坐标");
                mainBtn.setVisibility(View.GONE);
                stopBtn.setVisibility(View.VISIBLE);
            }
        }
    }

    @Override
    public void onSimChanged() {
        if (shown) refresh();
    }

    @Override
    public void onShow() {
        shown = true;
        map.setSource(Prefs.mapSource(act));
        SimState.addListener(this);
        startRealLocation();
        refresh();
    }

    @Override
    public void onHide() {
        shown = false;
        SimState.removeListener(this);
        stopRealLocation();
    }
}
