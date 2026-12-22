package dev.yingji.app;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 「收藏」页：收藏的地点、收藏的路线与最近模拟记录。 */
public class SavedTab implements MainTab {
    private final MainActivity act;
    private final ScrollView scroll;
    private final LinearLayout list;

    public SavedTab(MainActivity act) {
        this.act = act;
        scroll = new ScrollView(act);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        list = Ui.col(act);
        list.setPadding(Ui.dp(act, 20), Ui.dp(act, 10), Ui.dp(act, 20), Ui.dp(act, 24));
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @Override
    public View view() {
        return scroll;
    }

    @Override
    public void onShow() {
        rebuild();
    }

    @Override
    public void onHide() {
    }

    private void rebuild() {
        list.removeAllViews();
        list.addView(Ui.tv(act, "收藏", 28, Ui.TEXT, true));
        TextView sub = Ui.tv(act, "保存常用地点、路线，快速回看模拟记录", 13, Ui.TEXT2, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(act, 2);
        subLp.bottomMargin = Ui.dp(act, 14);
        list.addView(sub, subLp);

        List<Place> favs = Storage.favorites(act);
        addSection("收藏的地点", favs.isEmpty() ? null : String.valueOf(favs.size()));
        if (favs.isEmpty()) {
            addEmptyHint("在地图选点后点击 ☆ 星标，即可把常用位置收藏到这里");
        } else {
            for (Place p : favs) addPlaceRow(p);
        }

        List<Route> routes = Storage.routes(act);
        addSection("收藏的路线", routes.isEmpty() ? null : String.valueOf(routes.size()));
        if (routes.isEmpty()) {
            addEmptyHint("在「路线」中规划并保存的路线会显示在这里");
        } else {
            for (Route r : routes) addRouteRow(r);
        }

        List<RunRecord> history = Storage.history(act);
        addSectionWithAction("最近模拟", history.isEmpty() ? null : String.valueOf(history.size()), history.isEmpty());
        if (history.isEmpty()) {
            addEmptyHint("开始一次定点、路线或摇杆模拟后，这里会留下记录");
        } else {
            for (RunRecord rec : history) addRecordRow(rec);
        }
    }

    private void addSection(String title, String count) {
        LinearLayout row = Ui.row(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 14);
        lp.bottomMargin = Ui.dp(act, 6);
        row.addView(Ui.tv(act, title, 13, Ui.WHITE, true));
        if (count != null) {
            TextView c = Ui.tv(act, count, 12, Ui.TEXT3, false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Ui.dp(act, 6);
            row.addView(c, clp);
        }
        list.addView(row, lp);
    }

    private void addSectionWithAction(String title, String count, boolean hideAction) {
        LinearLayout row = Ui.row(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 14);
        lp.bottomMargin = Ui.dp(act, 6);
        row.addView(Ui.tv(act, title, 13, Ui.WHITE, true));
        if (count != null) {
            TextView c = Ui.tv(act, count, 12, Ui.TEXT3, false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Ui.dp(act, 6);
            row.addView(c, clp);
        }
        View spacer = new View(act);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        if (!hideAction) {
            TextView clear = Ui.textBtn(act, "清空记录", Ui.TEXT2);
            clear.setTextSize(13);
            clear.setOnClickListener(v -> new AlertDialog.Builder(act)
                    .setTitle("清空模拟记录？")
                    .setMessage("将删除全部最近模拟记录，收藏与路线不受影响。")
                    .setPositiveButton("清空", (d, w) -> {
                        Storage.clearHistory(act);
                        rebuild();
                        Ui.snackbar(act, "已清空模拟记录");
                    })
                    .setNegativeButton("取消", null)
                    .show());
            row.addView(clear);
        }
        list.addView(row, lp);
    }

    private void addEmptyHint(String text) {
        LinearLayout box = Ui.col(act);
        box.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 14, act));
        box.setPadding(Ui.dp(act, 16), Ui.dp(act, 14), Ui.dp(act, 16), Ui.dp(act, 14));
        TextView t = Ui.tv(act, text, 13, Ui.TEXT3, false);
        t.setLineSpacing(Ui.dpf(act, 2), 1f);
        box.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 2);
        lp.bottomMargin = Ui.dp(act, 4);
        list.addView(box, lp);
    }

    private LinearLayout baseRow(int iconRes, int iconTint, int iconBg, String title, String subTitle) {
        LinearLayout row = Ui.row(act);
        row.setBackground(Ui.ripple(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 16, act)));
        row.setElevation(Ui.dpf(act, 1));
        row.setPadding(Ui.dp(act, 12), Ui.dp(act, 10), Ui.dp(act, 4), Ui.dp(act, 10));

        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(iconBg, 20, act));
        ImageView icon = Ui.icon(act, iconRes, iconTint, 20);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        LinearLayout.LayoutParams iwlp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        iwlp.rightMargin = Ui.dp(act, 12);
        row.addView(iconWrap, iwlp);

        LinearLayout col = Ui.col(act);
        TextView t = Ui.tv(act, title, 15, Ui.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t);
        if (subTitle != null && !subTitle.isEmpty()) {
            TextView s = Ui.tv(act, subTitle, 12, Ui.TEXT2, false);
            s.setMaxLines(2);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(act, 2);
            col.addView(s, slp);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        ImageView more = Ui.iconButton(act, R.drawable.ic_more_vert, Ui.TEXT3, 18, 0);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        row.addView(more, mlp);
        return row;
    }

    private void addRow(View row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(act, 8);
        list.addView(row, lp);
    }

    private void addPlaceRow(Place p) {
        String sub = (p.address == null || p.address.isEmpty() ? "WGS-84 " + Geo.formatCoord(p.lat, p.lng) : p.address);
        LinearLayout row = baseRow(R.drawable.ic_place, Ui.BLUE, Ui.BLUE_SOFT, p.name.isEmpty() ? "未命名地点" : p.name, sub);
        row.setOnClickListener(v -> act.openLocation(p.copy()));
        ImageView more = (ImageView) row.getChildAt(row.getChildCount() - 1);
        more.setOnClickListener(v -> new AlertDialog.Builder(act)
                .setTitle(p.name.isEmpty() ? "未命名地点" : p.name)
                .setItems(new String[]{"重命名", "删除收藏"}, (d, which) -> {
                    if (which == 0) renamePlace(p);
                    else {
                        Storage.removeFavorite(act, p.id);
                        rebuild();
                        Ui.snackbar(act, "已移除收藏");
                    }
                }).show());
        addRow(row);
    }

    private void renamePlace(Place p) {
        EditText et = new EditText(act);
        et.setText(p.name);
        et.setSelection(et.getText().length());
        et.setSingleLine(true);
        et.setTextColor(Ui.TEXT);
        et.setHint("地点名称");
        et.setHintTextColor(Ui.HINT);
        FrameLayout wrap = new FrameLayout(act);
        wrap.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
        wrap.addView(et, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(act)
                .setTitle("重命名地点")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String v = et.getText().toString().trim();
                    if (v.isEmpty()) v = "未命名地点";
                    Storage.renameFavorite(act, p.id, v);
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void addRouteRow(Route r) {
        int n = r.points.size();
        String name = r.name == null || r.name.trim().isEmpty() ? "未命名路线" : r.name.trim();
        String sub = n + " 个途经点 · " + Route.playLabel(r.playMode) + " · " + Prefs.speedLabel(r.speedMode)
                + (n >= 2 ? " · " + Geo.formatDistance(r.distance()) : "");
        LinearLayout row = baseRow(R.drawable.ic_route, Ui.GREEN, Ui.GREEN_SOFT, name, sub);
        row.setOnClickListener(v -> RouteEditorActivity.open(act, r.id));
        ImageView more = (ImageView) row.getChildAt(row.getChildCount() - 1);
        more.setOnClickListener(btn -> {
            new AlertDialog.Builder(act)
                    .setTitle(name)
                    .setItems(new String[]{"重命名", "复制路线", "删除路线"}, (d, which) -> {
                        if (which == 0) {
                            EditText et = new EditText(act);
                            et.setText(r.name);
                            et.setSelection(et.getText().length());
                            et.setSingleLine(true);
                            et.setTextColor(Ui.TEXT);
                            et.setHintTextColor(Ui.HINT);
                            FrameLayout wrap = new FrameLayout(act);
                            wrap.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
                            wrap.addView(et, new FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                            new AlertDialog.Builder(act).setTitle("重命名路线").setView(wrap)
                                    .setPositiveButton("保存", (dd, ww) -> {
                                        String v = et.getText().toString().trim();
                                        r.name = v.isEmpty() ? "未命名路线" : v;
                                        Storage.saveRoute(act, r);
                                        rebuild();
                                    })
                                    .setNegativeButton("取消", null).show();
                        } else if (which == 1) {
                            Storage.duplicateRoute(act, r.id);
                            rebuild();
                            Ui.snackbar(act, "已复制为新路线");
                        } else {
                            if (SimState.isRouteRunning(r.id)) {
                                Ui.snackbar(act, "路线正在模拟中，请先停止后再删除");
                                return;
                            }
                            Storage.removeRoute(act, r.id);
                            rebuild();
                            Ui.snackbar(act, "已删除路线");
                        }
                    }).show();
        });
        addRow(row);
    }

    private void addRecordRow(RunRecord rec) {
        int icon;
        int tint;
        int bg;
        if ("route".equals(rec.mode)) {
            icon = R.drawable.ic_route;
            tint = Ui.GREEN;
            bg = Ui.GREEN_SOFT;
        } else if ("joystick".equals(rec.mode)) {
            icon = R.drawable.ic_joystick;
            tint = Ui.BLUE;
            bg = Ui.BLUE_SOFT;
        } else {
            icon = R.drawable.ic_place;
            tint = Ui.BLUE;
            bg = Ui.BLUE_SOFT;
        }
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(rec.time));
        String sub = (rec.detail == null ? "" : rec.detail) + " · 运行 " + Geo.formatClock(rec.durationSec * 1000) + " · " + time;
        LinearLayout row = baseRow(icon, tint, bg, rec.title, sub);
        row.setOnClickListener(v -> {
            if (!Double.isNaN(rec.lat) && !Double.isNaN(rec.lng) && (rec.lat != 0 || rec.lng != 0)) {
                act.openLocation(new Place(Storage.newId(), rec.title,
                        rec.detail + " · " + time, rec.lat, rec.lng));
            }
        });
        ImageView more = (ImageView) row.getChildAt(row.getChildCount() - 1);
        more.setOnClickListener(v -> new AlertDialog.Builder(act)
                .setTitle("模拟记录")
                .setItems(new String[]{"删除这条记录"}, (d, which) -> {
                    Storage.removeHistory(act, rec.id);
                    rebuild();
                }).show());
        addRow(row);
    }
}
