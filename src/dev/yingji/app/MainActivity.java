package dev.yingji.app;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 主界面：Google 风格底部导航 + 四个标签页。 */
public class MainActivity extends Activity {
    private static final String[] TITLES = {"位置", "路线", "收藏", "设置"};
    private static final int[] ICONS = {R.drawable.ic_place, R.drawable.ic_route, R.drawable.ic_star, R.drawable.ic_tune};

    private FrameLayout content;
    private final MainTab[] tabs = new MainTab[4];
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];
    private int current = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        View divider = new View(this);
        divider.setBackgroundColor(Ui.STROKE);
        root.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 0.7f))));

        LinearLayout nav = Ui.row(this);
        nav.setBackgroundColor(Ui.BG);
        nav.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        root.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 62)));
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setBackground(Ui.borderlessRipple());
            item.setClickable(true);
            item.setFocusable(true);
            ImageView icon = Ui.icon(this, ICONS[i], Ui.WHITE, 24);
            item.addView(icon);
            TextView label = Ui.tv(this, TITLES[i], 11, Ui.WHITE, false);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(this, 3);
            item.addView(label, llp);
            item.setOnClickListener(v -> switchTab(idx));
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            navIcons[i] = icon;
            navLabels[i] = label;
        }
        setContentView(root);

        tabs[0] = new LocationTab(this);
        tabs[1] = new RouteTab(this);
        tabs[2] = new SavedTab(this);
        tabs[3] = new SettingsTab(this);
        int tab = getIntent() == null ? 0 : getIntent().getIntExtra("tab", 0);
        switchTab(Math.max(0, Math.min(3, tab)));
        // 支持通过 Intent 直接打开指定路线（供快捷方式或外部调用）
        String openRoute = getIntent() == null ? null : getIntent().getStringExtra("openRoute");
        if (openRoute != null && !openRoute.isEmpty()) {
            RouteEditorActivity.open(this, openRoute);
        }
        // 启动时静默检查动态更新，并在有已下载完成的新版本包时提示安装
        UpdateChecker.onAppStart(this);
        // 快捷入口：直接打开捐赠页面
        if (getIntent() != null && getIntent().getBooleanExtra("openDonate", false)) {
            try {
                startActivity(new android.content.Intent(this, DonateActivity.class));
            } catch (Exception ignored) {
            }
        }
        // 快捷启动：按路线 id 直接开始路线模拟（供快捷方式 / 自动化调用）
        String startRoute = getIntent() == null ? null : getIntent().getStringExtra("startRoute");
        if (startRoute != null && !startRoute.isEmpty()) {
            Route r = Storage.route(this, startRoute);
            if (r == null || r.points.size() < 2) {
                Ui.snackbar(this, "未找到可用的路线");
            } else if (!Perms.hasLocation(this) || !Perms.canMock(this)) {
                Ui.snackbar(this, "请先在「设置」中完成定位权限与模拟位置应用设置");
            } else {
                MockService.startRoute(this, r.copy());
            }
        }
    }

    private void switchTab(int idx) {
        if (idx == current) {
            tabs[idx].onShow();
            return;
        }
        if (current >= 0) tabs[current].onHide();
        current = idx;
        content.removeAllViews();
        View v = tabs[idx].view();
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
        content.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        for (int i = 0; i < 4; i++) {
            boolean sel = i == idx;
            navIcons[i].setImageTintList(ColorStateList.valueOf(sel ? Ui.BLUE : Ui.WHITE));
            navLabels[i].setTextColor(Ui.WHITE);
            navLabels[i].setTypeface(Typeface.create(sel ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        }
        tabs[idx].onShow();
    }

    /** 从收藏 / 历史跳转到某个位置。 */
    public void openLocation(Place p) {
        LocationTab lt = (LocationTab) tabs[0];
        lt.locateTo(p, p.address == null || p.address.isEmpty());
        if (current != 0) switchTab(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        RouteOverlay.setOwnAppVisible(true);
        UpdateChecker.onForeground(this);
        if (current >= 0) tabs[current].onShow();
    }

    @Override
    protected void onPause() {
        if (current >= 0) tabs[current].onHide();
        RouteOverlay.setOwnAppVisible(false);
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (current >= 0) tabs[current].onShow();
    }

    @Override
    public void onBackPressed() {
        if (current != 0) {
            switchTab(0);
        } else {
            super.onBackPressed();
        }
    }
}
