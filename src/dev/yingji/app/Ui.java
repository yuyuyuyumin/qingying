package dev.yingji.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** 统一的 Google 风格控件工厂：圆角、配色、排版、水波纹与提示条。 */
public final class Ui {
    private Ui() {}

    // 黑 / 灰 / 白主题 + Google 淡蓝按钮
    public static final int BG = 0xFF0D0E10;
    public static final int SURFACE = 0xFF1A1C1F;
    public static final int SURFACE_2 = 0xFF272A2F;
    public static final int BLUE = 0xFF8AB4F8;
    public static final int BLUE_DARK = 0xFF669DF6;
    public static final int BLUE_SOFT = 0xFF28384F;
    public static final int GREEN = 0xFF81C995;
    public static final int GREEN_BRIGHT = 0xFF34A853;
    public static final int GREEN_SOFT = 0xFF1F3A2A;
    public static final int RED = 0xFFF28B82;
    public static final int RED_SOFT = 0xFF432B29;
    public static final int AMBER = 0xFFFDD663;
    public static final int AMBER_SOFT = 0xFF3D3420;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT2 = 0xFFFFFFFF;
    public static final int TEXT3 = 0xFFFFFFFF;
    public static final int STROKE = 0xFF34373C;
    public static final int DIVIDER = 0xFF2A2D32;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int TRACK = 0xFF34373C;
    public static final int PIN_RED = 0xFFEA4335;
    public static final int HINT = 0xB3FFFFFF;

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static float dpf(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static GradientDrawable round(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dpf(c, radiusDp));
        return g;
    }

    public static GradientDrawable roundStroke(int fill, int stroke, float strokeDp, float radiusDp, Context c) {
        GradientDrawable g = round(fill, radiusDp, c);
        g.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        return g;
    }

    public static GradientDrawable roundTop(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        float r = dpf(c, radiusDp);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return g;
    }

    public static GradientDrawable roundBottom(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        float r = dpf(c, radiusDp);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        return g;
    }

    public static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x1F000000), content, null);
    }

    public static Drawable rippleOn(int fill, float radiusDp, Context c) {
        return ripple(round(fill, radiusDp, c));
    }

    public static Drawable borderlessRipple() {
        return new RippleDrawable(ColorStateList.valueOf(0x1F000000), null, null);
    }

    // ---------------- 文本 ----------------

    public static TextView tv(Context c, CharSequence s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    // ---------------- 按钮 ----------------

    public static TextView btn(Context c, String text, boolean filled) {
        TextView t = tv(c, text, 15, WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 50));
        t.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        t.setBackground(ripple(round(filled ? BLUE : SURFACE_2, 25, c)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static TextView tonal(Context c, String text, int bg, int fg) {
        TextView t = tv(c, text, 15, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 46));
        t.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        t.setBackground(ripple(round(bg, 23, c)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static TextView outline(Context c, String text, int fg) {
        TextView t = tv(c, text, 15, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 46));
        t.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        t.setBackground(ripple(roundStroke(Color.TRANSPARENT, STROKE, 1, 23, c)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static TextView textBtn(Context c, String text, int color) {
        TextView t = tv(c, text, 14, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        t.setBackground(borderlessRipple());
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static TextView chip(Context c, String text) {
        TextView t = tv(c, text, 13, WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        t.setBackground(ripple(round(SURFACE_2, 18, c)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static void styleChip(TextView t, boolean selected, Context c) {
        t.setTextColor(WHITE);
        t.setBackground(ripple(round(selected ? BLUE : SURFACE_2, 18, c)));
    }

    public static TextView badge(Context c, String text, int bg, int fg) {
        TextView t = tv(c, text, 11, fg, true);
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setBackground(round(bg, 6, c));
        return t;
    }

    // ---------------- 图标 ----------------

    public static ImageView icon(Context c, int res, int tint, float sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new ViewGroup.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** 48dp 触控区域的圆形图标按钮。bgColor 为 0 时透明。 */
    public static ImageView iconButton(Context c, int res, int tint, float iconDp, int bgColor) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = dp(c, (48 - iconDp) / 2f);
        v.setPadding(pad, pad, pad, pad);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        if (bgColor == 0) {
            v.setBackground(borderlessRipple());
        } else {
            v.setBackground(ripple(round(bgColor, 24, c)));
        }
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    /** 圆形按钮：白底/蓝底，带阴影与居中的矢量图标。 */
    public static FrameLayout circleButton(Context c, int res, int tint, int bg, float sizeDp, float iconDp, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(ripple(round(bg, sizeDp / 2f, c)));
        f.setElevation(dpf(c, 3));
        f.setClickable(true);
        f.setFocusable(true);
        if (l != null) f.setOnClickListener(l);
        ImageView iv = icon(c, res, tint, iconDp);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(c, iconDp), dp(c, iconDp));
        ilp.gravity = Gravity.CENTER;
        f.addView(iv, ilp);
        return f;
    }

    // ---------------- 布局小工具 ----------------

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static void margins(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) p).setMargins(l, t, r, b);
            v.setLayoutParams(p);
        }
    }

    public static void divider(LinearLayout parent, Context c) {
        View v = new View(c);
        v.setBackgroundColor(DIVIDER);
        parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
    }

    // ---------------- 反馈 ----------------

    public static void snackbar(Activity a, String msg) {
        if (a == null || a.isFinishing()) return;
        ViewGroup root = a.findViewById(android.R.id.content);
        if (root == null) return;
        View old = root.findViewWithTag("yingji_snackbar");
        if (old != null) root.removeView(old);
        TextView t = new TextView(a);
        t.setTag("yingji_snackbar");
        t.setText(msg);
        t.setTextSize(14);
        t.setTextColor(WHITE);
        t.setPadding(dp(a, 18), dp(a, 12), dp(a, 18), dp(a, 12));
        t.setBackground(roundStroke(0xFF2E3238, 0xFF474C54, 1, 12, a));
        t.setElevation(dp(a, 8));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(a, 96);
        lp.leftMargin = dp(a, 24);
        lp.rightMargin = dp(a, 24);
        root.addView(t, lp);
        t.setAlpha(0f);
        t.setTranslationY(dp(a, 12));
        t.animate().alpha(1f).translationY(0f).setDuration(180).start();
        t.postDelayed(() -> {
            if (t.getParent() == null) return;
            t.animate().alpha(0f).translationY(dpf(a, 8)).setDuration(180)
                    .withEndAction(() -> {
                        if (t.getParent() != null) root.removeView(t);
                    }).start();
        }, 2600);
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void hideKeyboard(Activity a) {
        View f = a.getCurrentFocus();
        if (f != null) {
            InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
            f.clearFocus();
        }
    }
}
