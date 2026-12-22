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

import java.util.List;

/** 「路线」页：路线列表、新建、重命名 / 复制 / 删除。 */
public class RouteTab implements MainTab {
    private final MainActivity act;
    private final ScrollView scroll;
    private final LinearLayout list;

    public RouteTab(MainActivity act) {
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
        // 大标题
        LinearLayout header = Ui.row(act);
        LinearLayout titleCol = Ui.col(act);
        TextView title = Ui.tv(act, "路线", 28, Ui.TEXT, true);
        titleCol.addView(title);
        TextView sub = Ui.tv(act, "编辑途经点与运动方式，让位置沿路线连续移动", 13, Ui.TEXT2, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(act, 2);
        titleCol.addView(sub, subLp);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView addBtn = Ui.btn(act, "＋ 新建", true);
        addBtn.setTextSize(14);
        addBtn.setMinHeight(Ui.dp(act, 40));
        addBtn.setPadding(Ui.dp(act, 16), 0, Ui.dp(act, 16), 0);
        addBtn.setBackground(Ui.ripple(Ui.round(Ui.BLUE, 20, act)));
        addBtn.setOnClickListener(v -> RouteEditorActivity.open(act, null));
        header.addView(addBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(act, 40)));
        list.addView(header);

        List<Route> routes = Storage.routes(act);
        if (routes.isEmpty()) {
            list.addView(buildEmpty());
            return;
        }
        LinearLayout.LayoutParams firstLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        firstLp.topMargin = Ui.dp(act, 18);
        list.addView(sectionLabel("我的路线 · " + routes.size()), firstLp);
        for (Route r : routes) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(act, 10);
            list.addView(buildCard(r), lp);
        }
    }

    private TextView sectionLabel(String s) {
        TextView t = Ui.tv(act, s, 12, Ui.TEXT2, true);
        return t;
    }

    private View buildEmpty() {
        LinearLayout box = Ui.col(act);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(act, 60);
        box.setLayoutParams(blp);

        FrameLayout iconWrap = new FrameLayout(act);
        iconWrap.setBackground(Ui.round(Ui.BLUE_SOFT, 36, act));
        ImageView icon = Ui.icon(act, R.drawable.ic_route, Ui.BLUE, 36);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 36), Ui.dp(act, 36));
        ilp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, ilp);
        box.addView(iconWrap, new LinearLayout.LayoutParams(Ui.dp(act, 72), Ui.dp(act, 72)));

        TextView t = Ui.tv(act, "还没有路线", 18, Ui.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(act, 16);
        box.addView(t, tlp);

        TextView d = Ui.tv(act, "添加两个以上途经点，设置步行 / 跑步 / 骑行速度与单次、循环、往返回放，\n让模拟位置像真实出行一样移动。", 13, Ui.TEXT2, false);
        d.setGravity(Gravity.CENTER);
        d.setLineSpacing(Ui.dpf(act, 3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(act, 8);
        dlp.leftMargin = Ui.dp(act, 12);
        dlp.rightMargin = Ui.dp(act, 12);
        box.addView(d, dlp);

        TextView btn = Ui.btn(act, "新建路线", true);
        LinearLayout.LayoutParams btnlp = new LinearLayout.LayoutParams(
                Ui.dp(act, 160), Ui.dp(act, 48));
        btnlp.topMargin = Ui.dp(act, 22);
        btnlp.gravity = Gravity.CENTER_HORIZONTAL;
        btn.setOnClickListener(v -> RouteEditorActivity.open(act, null));
        box.addView(btn, btnlp);
        return box;
    }

    private View buildCard(Route r) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.ripple(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 18, act)));
        card.setElevation(Ui.dpf(act, 1));
        card.setPadding(Ui.dp(act, 16), Ui.dp(act, 14), Ui.dp(act, 6), Ui.dp(act, 14));
        card.setClickable(true);
        card.setOnClickListener(v -> RouteEditorActivity.open(act, r.id));

        LinearLayout topRow = Ui.row(act);
        String name = r.name == null || r.name.trim().isEmpty() ? "未命名路线" : r.name.trim();
        TextView nameTv = Ui.tv(act, name, 16, Ui.TEXT, true);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topRow.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        ImageView more = Ui.iconButton(act, R.drawable.ic_more_vert, Ui.TEXT3, 20, 0);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(act, 40), Ui.dp(act, 40));
        mlp.rightMargin = Ui.dp(act, 4);
        more.setOnClickListener(v -> showMenu(r));
        topRow.addView(more, mlp);
        card.addView(topRow);

        int n = r.points.size();
        String meta;
        if (n < 2) {
            meta = n + " 个途经点 · 尚未成线";
        } else {
            meta = n + " 个途经点 · " + Geo.formatDistance(r.distance()) + " · "
                    + Prefs.speedLabel(r.speedMode) + "约 " + Geo.formatDuration(r.durationSec(act));
        }
        TextView metaTv = Ui.tv(act, meta, 13, Ui.TEXT2, false);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = Ui.dp(act, 4);
        metaLp.rightMargin = Ui.dp(act, 10);
        card.addView(metaTv, metaLp);

        LinearLayout badges = Ui.row(act);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(act, 10);
        blp.rightMargin = Ui.dp(act, 10);
        card.addView(badges, blp);
        badges.addView(Ui.badge(act, Route.playLabel(r.playMode), Ui.BLUE_SOFT, Ui.WHITE));
        TextView sp = Ui.badge(act, Prefs.speedLabel(r.speedMode), Ui.SURFACE_2, Ui.WHITE);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.leftMargin = Ui.dp(act, 6);
        badges.addView(sp, bl);
        if (SimState.isRouteRunning(r.id)) {
            TextView run = Ui.badge(act, "模拟中", Ui.GREEN_SOFT, Ui.WHITE);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.leftMargin = Ui.dp(act, 6);
            badges.addView(run, rl);
        }
        return card;
    }

    private void showMenu(Route r) {
        String[] items = {"重命名", "复制路线", "删除路线"};
        new AlertDialog.Builder(act)
                .setTitle(r.name == null || r.name.trim().isEmpty() ? "未命名路线" : r.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) rename(r);
                    else if (which == 1) {
                        Storage.duplicateRoute(act, r.id);
                        Ui.snackbar(act, "已复制为新路线");
                        rebuild();
                    } else {
                        if (SimState.isRouteRunning(r.id)) {
                            Ui.snackbar(act, "路线正在模拟中，请先停止后再删除");
                            return;
                        }
                        new AlertDialog.Builder(act)
                                .setTitle("删除路线？")
                                .setMessage("「" + (r.name == null || r.name.trim().isEmpty() ? "未命名路线" : r.name)
                                        + "」删除后无法恢复。")
                                .setPositiveButton("删除", (dd, ww) -> {
                                    Storage.removeRoute(act, r.id);
                                    rebuild();
                                    Ui.snackbar(act, "已删除路线");
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                })
                .show();
    }

    private void rename(Route r) {
        EditText et = new EditText(act);
        et.setText(r.name);
        et.setSelection(et.getText().length());
        et.setSingleLine(true);
        et.setTextColor(Ui.TEXT);
        et.setHint("路线名称");
        et.setHintTextColor(Ui.HINT);
        FrameLayout wrap = new FrameLayout(act);
        wrap.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), 0);
        wrap.addView(et, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(act)
                .setTitle("重命名路线")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String v = et.getText().toString().trim();
                    if (v.isEmpty()) v = "未命名路线";
                    r.name = v;
                    Storage.saveRoute(act, r);
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
