package dev.yingji.app;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.navlab.dynamicnav.ExpandTabBar;
import com.navlab.dynamicnav.NavIcons;
import com.navlab.dynamicnav.OnNavItemSelectedListener;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;

/**
 * 轻盈主导航（导航栏 + 搜索框改造版）。
 *
 * <p>完整复用 {@link MainActivity} 的页面逻辑（四个标签页、外部 Intent 入口、更新检查、
 * 权限回执等），只改造两处：</p>
 * <ul>
 *   <li>底部导航换成 UI 设计库「弹性伸缩（Elastic Expand）」，并改为悬浮在页面之上的
 *       圆角玻璃胶囊——页面内容铺满全屏，地图 / 列表直接透出到胶囊背后，不再有整条黑边；</li>
 *   <li>位置页的搜索框接入 UI 设计库「搜索框隐藏（Hidden Search）」：未点击时收起为右侧
 *       与定位 / 指北针按钮同列的圆形搜索按钮，点击后展开为完整搜索框。</li>
 * </ul>
 *
 * <p>2.0.2 的页面类直接持有 {@code MainActivity} 类型，因此沿用继承 + 反射的方式接入，
 * 不复制业务逻辑。</p>
 */
public class MainNavActivity extends MainActivity {

    // 悬浮胶囊配色：沿用 2.0.2 的 SURFACE / STROKE / 蓝色指示胶囊
    private static final int PAGE_BG = 0xFF0D0E10;
    private static final int DOCK_FILL = 0xFF1A1C1F;
    private static final int DOCK_STROKE = 0xFF34373C;
    private static final int NAV_IDLE = 0xB3FFFFFF;
    private static final int NAV_ACTIVE_BG = 0xFF0B57D0;
    private static final int NAV_ACTIVE_FG = 0xFFFFFFFF;
    private static final int NAV_ACTIVE_STROKE = 0x668AB4F8;

    // 悬浮胶囊尺寸（dp）：胶囊高 40 + 上下内边距 4×2 = 48（与右侧圆形功能键同直径），圆角取其一半
    private static final int BAR_HEIGHT_DP = 40;
    private static final int DOCK_PAD_Y_DP = 4;
    private static final int DOCK_PAD_X_DP = 8;
    private static final int DOCK_RADIUS_DP = 24;
    private static final int OUTER_TOP_DP = 4;
    private static final int OUTER_BOTTOM_DP = 10;

    /** 悬浮导航整体占位高度（dp）：4 + 48 + 10 = 62。 */
    private static final int NAV_COVER_DP = OUTER_TOP_DP + BAR_HEIGHT_DP + DOCK_PAD_Y_DP * 2 + OUTER_BOTTOM_DP;

    private static final Field F_CONTENT;
    private static final Field F_CURRENT;
    private static final Field F_TABS;
    private static final Method M_SWITCH_TAB;

    static {
        Field content = null;
        Field current = null;
        Field tabs = null;
        Method switchTab = null;
        try {
            content = MainActivity.class.getDeclaredField("content");
            content.setAccessible(true);
            current = MainActivity.class.getDeclaredField("current");
            current.setAccessible(true);
            tabs = MainActivity.class.getDeclaredField("tabs");
            tabs.setAccessible(true);
            switchTab = MainActivity.class.getDeclaredMethod("switchTab", int.class);
            switchTab.setAccessible(true);
        } catch (Throwable ignored) {
            // 若基类结构变化则退化为不改造，不影响应用启动
        }
        F_CONTENT = content;
        F_CURRENT = current;
        F_TABS = tabs;
        M_SWITCH_TAB = switchTab;
    }

    private ExpandTabBar nav;
    private MilePauseGuard mileGuard;
    private HiddenSearchController search;
    private FrameLayout contentRef;
    private View locationRootRef;
    private Object locationTabRef;
    private Field fLocationCard;
    private final IdentityHashMap<View, int[]> padOrigins = new IdentityHashMap<>();
    private int bottomInsetPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (F_CONTENT == null || F_CURRENT == null || F_TABS == null || M_SWITCH_TAB == null) {
            return;
        }
        try {
            FrameLayout content = (FrameLayout) F_CONTENT.get(this);
            if (content == null || !(content.getParent() instanceof ViewGroup)) return;
            contentRef = content;

            // 1. 重组视图层级：页面内容铺满全屏，悬浮导航叠在其底部之上。
            //    2.0.2 的旧导航栏与分隔线留在被替换的旧容器里，不再展示。
            FrameLayout container = new FrameLayout(this);
            container.setBackgroundColor(PAGE_BG);
            ((ViewGroup) content.getParent()).removeView(content);
            container.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            View area = createNavArea();
            container.addView(area, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            setContentView(container);

            // 2. 导航状态与监听
            nav.setSelectedIndex(currentTab());
            nav.setOnNavItemSelectedListener(new OnNavItemSelectedListener() {
                @Override
                public void onNavItemSelected(int index, String label) {
                    switchTabTo(index);
                }
            });
            area.post(new Runnable() {
                @Override
                public void run() {
                    area.requestApplyInsets();
                }
            });

            // 3. 位置页搜索框收起为图标 + 各页底部避让
            ensureSearch();
            if (search != null) search.sync();
            applyTabInsets();

            // 4. 按里程暂停：监听模拟状态，路线页挂设置卡片
            mileGuard = new MilePauseGuard(this);
            mileGuard.start();
            attachMileGuard();
        } catch (Throwable ignored) {
        }
    }

    /** 悬浮胶囊：外层透明区域负责留白与 insets，内层圆角玻璃胶囊包裹弹性伸缩导航。 */
    private View createNavArea() {
        final int outerTop = dp(OUTER_TOP_DP);
        final int outerBottom = dp(OUTER_BOTTOM_DP);

        ExpandTabBar bar = new ExpandTabBar(this);
        bar.setItems(
                new ExpandTabBar.Item("位置", NavIcons.Icon.PLACE),
                new ExpandTabBar.Item("路线", NavIcons.Icon.ROUTE),
                new ExpandTabBar.Item("收藏", NavIcons.Icon.STAR),
                new ExpandTabBar.Item("设置", NavIcons.Icon.TUNE));
        bar.setColors(NAV_IDLE, NAV_ACTIVE_BG, NAV_ACTIVE_FG);
        bar.setActiveStroke(NAV_ACTIVE_STROKE, 1f);
        bar.setStretchToFill(true);
        bar.setCollapsedWidthDp(52f);
        bar.setBarHeightDp(BAR_HEIGHT_DP);
        bar.setIconSizeDp(22f);
        bar.setGapDp(8f);
        bar.setLabelGapDp(8f);
        bar.setTextSizeSp(14f);

        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setShape(GradientDrawable.RECTANGLE);
        dockBg.setColor(DOCK_FILL);
        dockBg.setCornerRadius(dp(DOCK_RADIUS_DP));
        dockBg.setStroke(Math.max(1, dp(1)), DOCK_STROKE);

        FrameLayout dock = new FrameLayout(this);
        dock.setBackground(dockBg);
        dock.setPadding(dp(DOCK_PAD_X_DP), dp(DOCK_PAD_Y_DP), dp(DOCK_PAD_X_DP), dp(DOCK_PAD_Y_DP));
        dock.setElevation(dp(8));
        dock.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final FrameLayout area = new FrameLayout(this);
        area.setClipChildren(false);
        area.setClipToPadding(false);
        area.setPadding(0, outerTop, 0, outerBottom);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dockLp.leftMargin = dp(12);
        dockLp.rightMargin = dp(12);
        area.addView(dock, dockLp);
        // 长按 / 按住横向滑动：手指路过哪个标签，对应页面立即显示（拖动预览切换）
        bar.setOnTouchListener(new View.OnTouchListener() {
            private int previewIndex = -1;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                float x = event.getX();
                int width = v.getWidth();
                if (action == MotionEvent.ACTION_DOWN) {
                    previewIndex = currentTab();
                    return false;
                }
                if (action == MotionEvent.ACTION_MOVE && width > 0 && x >= 0 && x <= width) {
                    int idx = (int) (x / (width / 4f));
                    if (idx < 0) idx = 0;
                    if (idx > 3) idx = 3;
                    if (idx != previewIndex) {
                        previewIndex = idx;
                        if (idx != currentTab()) switchTabTo(idx);
                    }
                }
                return false;
            }
        });

        area.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            @SuppressWarnings("deprecation")
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = Math.max(0, insets.getSystemWindowInsetBottom());
                if (bottom != bottomInsetPx) {
                    bottomInsetPx = bottom;
                    int wanted = outerBottom + bottom;
                    if (v.getPaddingBottom() != wanted) {
                        v.setPadding(0, outerTop, 0, wanted);
                    }
                    applyTabInsets();
                }
                return insets.consumeSystemWindowInsets();
            }
        });
        nav = bar;
        return area;
    }

    // ------------------------------------------------------------------
    // 搜索框隐藏（LocationTab）
    // ------------------------------------------------------------------

    private void ensureSearch() {
        if (search != null || locationTabRef != null) return;
        Object loc = locationTab();
        if (loc == null) return;
        locationTabRef = loc;
        try {
            Field f = loc.getClass().getDeclaredField("card");
            f.setAccessible(true);
            fLocationCard = f;
        } catch (Throwable ignored) {
            fLocationCard = null;
        }
        HiddenSearchController c = new HiddenSearchController(this, loc);
        if (!c.isActive()) return;
        search = c;
        locationRootRef = c.rootView();
        // 地图触摸守护：降低双指旋转灵敏度 + 搜索框触摸兜底
        new MapTouchGuard(loc, c);
    }

    private Object locationTab() {
        try {
            Object arr = F_TABS.get(this);
            if (arr != null && Array.getLength(arr) > 0) return Array.get(arr, 0);
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 各页面底部避让（导航悬浮后内容铺满全屏）
    // ------------------------------------------------------------------

    private void applyTabInsets() {
        FrameLayout content = contentRef;
        if (content == null) return;
        int cover = dp(NAV_COVER_DP) + bottomInsetPx;
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child == null) continue;
            if (locationRootRef != null && child == locationRootRef) {
                // 位置页：地图保持全屏透出到悬浮导航背后，只把底部信息卡片上移
                applyLocationCardOffset(cover);
            } else {
                // 其余列表 / 设置页：底部留出导航高度，最后一项不被遮住
                applyBottomInset(child, cover);
            }
        }
    }

    private void applyLocationCardOffset(int cover) {
        if (fLocationCard == null || locationTabRef == null) return;
        try {
            Object card = fLocationCard.get(locationTabRef);
            if (!(card instanceof View)) return;
            View v = (View) card;
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof FrameLayout.LayoutParams)) return;
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
            int want = dp(12) + cover;
            if (flp.bottomMargin != want) {
                flp.bottomMargin = want;
                v.setLayoutParams(flp);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyBottomInset(View root, int cover) {
        int[] orig = padOrigins.get(root);
        if (orig == null) {
            orig = new int[]{root.getPaddingLeft(), root.getPaddingTop(),
                    root.getPaddingRight(), root.getPaddingBottom()};
            padOrigins.put(root, orig);
        }
        int newBottom = orig[3] + cover;
        if (root.getPaddingBottom() != newBottom) {
            root.setPadding(orig[0], orig[1], orig[2], newBottom);
        }
        if (root instanceof ViewGroup && !((ViewGroup) root).getClipToPadding()) {
            ((ViewGroup) root).setClipToPadding(false);
        }
    }

    // ------------------------------------------------------------------
    // 导航与标签切换
    // ------------------------------------------------------------------

    /** 通过父类私有 switchTab 完成页面切换（与 2.0.2 的切换逻辑完全一致）。 */
    private void switchTabTo(int index) {
        if (search != null) search.collapseImmediate();
        try {
            M_SWITCH_TAB.invoke(this, index);
        } catch (Throwable ignored) {
        }
        ensureSearch();
        if (search != null) search.sync();
        applyTabInsets();
        attachMileGuard();
    }

    private int currentTab() {
        try {
            return F_CURRENT.getInt(this);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 父类内部直接切换页面时（返回键、通知跳转、收藏跳转等），让新导航与搜索状态跟上。 */
    private void syncNav() {
        ensureSearch();
        if (nav != null) {
            int cur = currentTab();
            if (cur >= 0 && cur != nav.getSelectedIndex()) {
                nav.setSelectedIndex(cur);
            }
        }
        if (search != null) search.sync();
        applyTabInsets();
        attachMileGuard();
    }

    private void attachMileGuard() {
        if (mileGuard == null) return;
        try {
            Object arr = F_TABS.get(this);
            if (arr != null && Array.getLength(arr) > 1) {
                Object rt = Array.get(arr, 1);
                if (rt != null) mileGuard.attachRouteTab(rt);
            }
        } catch (Throwable ignored) {
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncNav();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        syncNav();
    }

    @Override
    public void onBackPressed() {
        if (search != null && search.handleBack()) return;
        super.onBackPressed();
        syncNav();
    }

    @Override
    public void openLocation(Place p) {
        super.openLocation(p);
        syncNav();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        syncNav();
    }

    @Override
    protected void onDestroy() {
        if (mileGuard != null) mileGuard.stop();
        super.onDestroy();
    }
}
