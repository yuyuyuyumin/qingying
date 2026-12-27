package dev.yingji.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.os.Build;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 「搜索框隐藏」（对应 UI 设计库 功能区/搜索框隐藏 UIHiddenSearch）。
 *
 * <p>未点击时，2.0.2 的搜索栏收起为右侧栏顶部的圆形搜索按钮，与定位、指北针按钮同列对齐；
 * 点击后搜索栏从右侧向左展开为完整宽度（右缘固定）。展开时：</p>
 * <ul>
 *   <li>点击地图等外部区域 → 自动收起（closeOnOutside）；</li>
 *   <li>键盘收起 / 焦点离开输入框 → 自动收起（不搜索时隐藏）；</li>
 *   <li>展开、收起动画直接对搜索栏做 measure/layout，不触发整页重排，地图不会被带着滑动；</li>
 *   <li>若触摸落在搜索框范围内却漏到地图层，会在地图触摸监听里被吞掉，避免地图被拖动。</li>
 * </ul>
 * 全部通过反射驱动 2.0.2 的 {@code LocationTab}，不修改其业务逻辑。
 */
final class HiddenSearchController {

    private static final int FAB_SIZE_DP = 48;
    private static final int FAB_TOP_DP = 10;
    private static final int FAB_END_DP = 12;
    private static final int FAB_ICON_DP = 20;

    private static final int PAD_L_DP = 16;
    private static final int PAD_R_DP = 8;

    private static final int EXPAND_MS = 260;
    private static final int COLLAPSE_MS = 200;

    private static final int FAB_BG = 0xFF272A2F;
    private static final int FAB_STROKE = 0xFF34373C;
    private static final int FAB_ICON_TINT = 0xFF8AB4F8;

    private final MainActivity act;
    private final Object tab;
    private final Class<?> tabClass;

    private FrameLayout root;
    private LinearLayout pill;
    private EditText et;
    private ImageView icon;

    private Field fExpanded;
    private Field fInternalFocus;
    private Field fWidthAnimator;
    private Method mAvailableFull;
    private Method mShowKeyboard;

    private View fab;
    private ValueAnimator animator;
    private boolean active;
    private boolean expanded;
    private boolean collapsing;
    private boolean imeOpen;

    HiddenSearchController(MainActivity act, Object locationTab) {
        this.act = act;
        this.tab = locationTab;
        this.tabClass = locationTab.getClass();
        FrameLayout r = null;
        LinearLayout p = null;
        EditText e = null;
        ImageView ic = null;
        Field fExp = null;
        Field fFocus = null;
        Field fAnim = null;
        Method mFull = null;
        Method mKeyboard = null;
        try {
            r = (FrameLayout) field("root", locationTab);
            p = (LinearLayout) field("searchPill", locationTab);
            e = (EditText) field("searchEt", locationTab);
            ic = (ImageView) field("searchIcon", locationTab);
            fExp = tabClass.getDeclaredField("searchExpanded");
            fExp.setAccessible(true);
            fFocus = tabClass.getDeclaredField("searchInternalFocusChange");
            fFocus.setAccessible(true);
            fAnim = tabClass.getDeclaredField("searchWidthAnimator");
            fAnim.setAccessible(true);
            mFull = tabClass.getDeclaredMethod("availableFullWidthPx");
            mFull.setAccessible(true);
            try {
                mKeyboard = tabClass.getDeclaredMethod("showSearchKeyboard");
                mKeyboard.setAccessible(true);
            } catch (Throwable ignored) {
                mKeyboard = null;
            }
        } catch (Throwable ignored) {
        }
        this.root = r;
        this.pill = p;
        this.et = e;
        this.icon = ic;
        this.fExpanded = fExp;
        this.fInternalFocus = fFocus;
        this.fWidthAnimator = fAnim;
        this.mAvailableFull = mFull;
        this.mShowKeyboard = mKeyboard;
        this.active = r != null && p != null && e != null && fExp != null;

        if (active) {
            try {
                install();
            } catch (Throwable t) {
                active = false;
            }
        }
    }

    private Object field(String name, Object target) throws Exception {
        Field f = tabClass.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    boolean isActive() {
        return active;
    }

    View rootView() {
        return root;
    }

    /** 安装圆形搜索按钮并初始收起。 */
    private void install() {
        fab = buildFab();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(FAB_SIZE_DP), dp(FAB_SIZE_DP), Gravity.TOP | Gravity.END);
        lp.topMargin = dp(FAB_TOP_DP);
        lp.rightMargin = dp(FAB_END_DP);
        root.addView(fab, lp);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expand();
            }
        });
        pill.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (!active || animator != null || collapsing) return;
                if (!expanded && v.getWidth() > 0) {
                    // 被 LocationTab 内部（如 onHide、布局变化）重置为全宽时重新收起
                    commitWidth(0);
                    setFabVisible(true);
                }
            }
        });

        // 地图层触摸兜底（防拖动地图 / 点击外部收起）由 MapTouchGuard 统一处理。

        // 焦点离开输入框 → 收起
        try {
            root.getViewTreeObserver().addOnGlobalFocusChangeListener(
                    new ViewTreeObserver.OnGlobalFocusChangeListener() {
                        @Override
                        public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                            if (!active || animator != null) return;
                            if (expanded && oldFocus == et && newFocus != et) {
                                collapse();
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        // 键盘收起 → 收起（不搜索时隐藏）
        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            if (!active) return;
                            boolean open = isImeOpen();
                            boolean was = imeOpen;
                            imeOpen = open;
                            if (was && !open && expanded && animator == null) {
                                collapse();
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        collapseImmediate();
    }

    private View buildFab() {
        FrameLayout button = new FrameLayout(act);
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription("搜索地点");

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(FAB_BG);
        bg.setStroke(Math.max(1, dp(1)), FAB_STROKE);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF), bg, null));
        button.setElevation(dp(4));

        ImageView iv = new ImageView(act);
        Drawable src = icon.getDrawable();
        if (src != null) {
            Drawable copy;
            Drawable.ConstantState cs = src.getConstantState();
            if (cs != null) {
                copy = cs.newDrawable(act.getResources()).mutate();
            } else {
                copy = src;
            }
            copy.setTint(FAB_ICON_TINT);
            iv.setImageDrawable(copy);
        }
        button.addView(iv, new FrameLayout.LayoutParams(
                dp(FAB_ICON_DP), dp(FAB_ICON_DP), Gravity.CENTER));
        return button;
    }

    // ------------------------------------------------------------------
    // 展开 / 收起
    // ------------------------------------------------------------------

    void expand() {
        if (!active) return;
        if (expanded && animator == null) return;
        cancelAnimator();
        cancelTabAnimator();
        if (fab != null) fab.setVisibility(View.GONE);
        expanded = true;
        collapsing = false;
        int to = fullWidth();
        if (to <= 0) {
            finishExpanded();
            return;
        }
        animate(currentWidth(), to, EXPAND_MS, true);
    }

    void collapse() {
        if (!active) return;
        if (!expanded && animator == null) {
            collapseImmediate();
            return;
        }
        cancelTabAnimator();
        expanded = false;
        collapsing = true;
        int from = currentWidth();
        if (from <= 0) {
            finishCollapsed();
            return;
        }
        animate(from, 0, COLLAPSE_MS, false);
    }

    /** 无动画立即收起（切换标签时使用）。 */
    void collapseImmediate() {
        if (!active) return;
        cancelAnimator();
        cancelTabAnimator();
        expanded = false;
        collapsing = false;
        commitWidth(0);
        setField(fExpanded, false);
        clearFocusAndHideIme();
        setFabVisible(true);
    }

    /** 返回键：搜索处于展开（或动画中）时收起并消费事件。 */
    boolean handleBack() {
        if (!active) return false;
        if (expanded || animator != null) {
            collapse();
            return true;
        }
        return false;
    }

    /** 与 LocationTab 的界面状态对齐（父类内部切页 / onHide 重置宽度后自愈）。 */
    void sync() {
        if (!active || animator != null) return;
        if (!expanded) {
            if (currentWidth() > 0) commitWidth(0);
            setFabVisible(true);
        } else {
            int full = fullWidth();
            if (full > 0 && currentWidth() != full) commitWidth(full);
            setFabVisible(false);
        }
    }

    private void animate(int from, int to, int duration, final boolean expanding) {
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(duration);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                applyWidth((Integer) animation.getAnimatedValue());
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator == animation) animator = null;
                if (canceled) return;
                if (expanding) finishExpanded();
                else finishCollapsed();
            }
        });
        animator = a;
        a.start();
    }

    private void finishExpanded() {
        collapsing = false;
        commitWidth(fullWidth());
        setField(fExpanded, true);
        focusAndShowKeyboard();
        setFabVisible(false);
    }

    private void finishCollapsed() {
        collapsing = false;
        commitWidth(0);
        setField(fExpanded, false);
        clearFocusAndHideIme();
        setFabVisible(true);
    }

    // ------------------------------------------------------------------
    // 几何与工具
    // ------------------------------------------------------------------

    /**
     * 直接对搜索栏做 measure/layout（右缘固定、左缘伸缩），不调用 setLayoutParams，
     * 因此不会触发整页重新布局，地图等内容不会被带着滑动。
     */
    private void applyWidth(int width) {
        if (width < 0) width = 0;
        try {
            int top = pill.getTop();
            int bottom = pill.getBottom();
            int right = pill.getRight();
            int height = bottom - top;
            if (height > 0 && right > 0) {
                int oldLeft = pill.getLeft();
                int newLeft = right - width;
                if (newLeft != oldLeft) {
                    pill.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                    pill.layout(newLeft, top, right, bottom);
                    if (newLeft > oldLeft) {
                        // 收缩时露出的区域交给父视图重绘
                        View parent = (View) pill.getParent();
                        if (parent != null) parent.invalidate(oldLeft, top, newLeft, bottom);
                    }
                    pill.invalidate();
                }
            } else {
                ViewGroup.LayoutParams lp = pill.getLayoutParams();
                if (lp != null && lp.width != width) {
                    lp.width = width;
                    pill.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
        int padL = dp(PAD_L_DP);
        int padR = dp(PAD_R_DP);
        if (pill.getPaddingLeft() != padL || pill.getPaddingRight() != padR) {
            pill.setPadding(padL, 0, padR, 0);
        }
        float alpha = Math.min(1f, width / (float) dp(FAB_SIZE_DP));
        if (pill.getAlpha() != alpha) pill.setAlpha(alpha);
    }

    /** 动画结束 / 非动画切换时写入最终宽度与 LayoutParams，保持与常规布局一致。 */
    private void commitWidth(int width) {
        applyWidth(width);
        try {
            ViewGroup.LayoutParams lp = pill.getLayoutParams();
            if (lp != null && lp.width != width) {
                lp.width = width;
                pill.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    private int currentWidth() {
        int w = pill.getWidth();
        if (w > 0) return w;
        ViewGroup.LayoutParams lp = pill.getLayoutParams();
        if (lp != null && lp.width > 0) return lp.width;
        return 0;
    }

    private int fullWidth() {
        if (mAvailableFull != null) {
            try {
                Object r = mAvailableFull.invoke(tab);
                if (r instanceof Integer && (Integer) r > 0) return (Integer) r;
            } catch (Throwable ignored) {
            }
        }
        int rootW = root.getWidth();
        if (rootW <= 0) {
            rootW = act.getResources().getDisplayMetrics().widthPixels;
        }
        return Math.max(0, rootW - dp(24));
    }

    boolean isPointInPill(float rawX, float rawY) {
        try {
            if (pill == null || currentWidth() <= 0) return false;
            int[] loc = new int[2];
            pill.getLocationOnScreen(loc);
            return rawX >= loc[0] && rawX <= loc[0] + pill.getWidth()
                    && rawY >= loc[1] && rawY <= loc[1] + pill.getHeight();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 供 MapTouchGuard 调用：返回 true 表示触摸落在搜索框范围内、应被吞掉（不拖动地图）。 */
    boolean onMapTouch(MotionEvent event) {
        if (!active || event == null || event.getActionMasked() != MotionEvent.ACTION_DOWN) return false;
        if (isPointInPill(event.getRawX(), event.getRawY())) return true;
        if (expanded || animator != null) collapse();
        return false;
    }

    private boolean isImeOpen() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                View rootView = pill.getRootView();
                if (rootView != null) {
                    WindowInsets wi = rootView.getRootWindowInsets();
                    if (wi != null) return wi.isVisible(WindowInsets.Type.ime());
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Rect r = new Rect();
            pill.getWindowVisibleDisplayFrame(r);
            int screenH = pill.getRootView().getHeight();
            if (screenH <= 0) return false;
            return screenH - r.bottom > screenH * 0.15f;
        } catch (Throwable t) {
            return false;
        }
    }

    private void focusAndShowKeyboard() {
        try {
            et.requestFocus();
        } catch (Throwable ignored) {
        }
        try {
            if (mShowKeyboard != null) {
                mShowKeyboard.invoke(tab);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            InputMethodManager imm = (InputMethodManager)
                    act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT);
        } catch (Throwable ignored) {
        }
    }

    private void clearFocusAndHideIme() {
        setField(fInternalFocus, true);
        try {
            et.clearFocus();
        } catch (Throwable ignored) {
        }
        try {
            InputMethodManager imm = (InputMethodManager)
                    act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(et.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        setField(fInternalFocus, false);
    }

    private void setFabVisible(boolean visible) {
        if (fab == null) return;
        int want = visible ? View.VISIBLE : View.GONE;
        if (fab.getVisibility() != want) fab.setVisibility(want);
    }

    private void cancelAnimator() {
        if (animator != null) {
            ValueAnimator running = animator;
            animator = null;
            running.cancel();
        }
    }

    private void cancelTabAnimator() {
        if (fWidthAnimator == null) return;
        try {
            Object v = fWidthAnimator.get(tab);
            if (v instanceof ValueAnimator) {
                ((ValueAnimator) v).cancel();
                fWidthAnimator.set(tab, null);
            }
        } catch (Throwable ignored) {
        }
    }

    private void setField(Field f, boolean value) {
        if (f == null) return;
        try {
            f.setBoolean(tab, value);
        } catch (Throwable ignored) {
        }
    }

    private int dp(float value) {
        return Math.round(value * act.getResources().getDisplayMetrics().density);
    }
}
