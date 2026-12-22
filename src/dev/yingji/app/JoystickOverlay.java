package dev.yingji.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** 悬浮摇杆：可拖动、可关闭；拖动圆点控制移动方向与速度。 */
public final class JoystickOverlay {
    private JoystickOverlay() {}

    private static JoystickOverlay inst;
    private Context ctx;
    private WindowManager wm;
    private View root;
    private JoystickPad pad;
    private WindowManager.LayoutParams lp;

    private JoystickOverlay(Context c) {
        this.ctx = c;
        this.wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    public static boolean isShowing() {
        return inst != null;
    }

    public static boolean show(Context c) {
        if (inst != null) return true;
        if (!Perms.canOverlay(c)) return false;
        try {
            JoystickOverlay o = new JoystickOverlay(c.getApplicationContext());
            o.attach();
            inst = o;
            return true;
        } catch (Throwable t) {
            inst = null;
            return false;
        }
    }

    public static void hideStatic(Context c) {
        JoystickOverlay o = inst;
        inst = null;
        if (o != null) o.detach();
    }

    private void attach() {
        int padSize = Ui.dp(ctx, 156);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 2), Ui.dp(ctx, 4), Ui.dp(ctx, 4));
        GradientDrawable boxBg = Ui.round(0xE61E2126, 28, ctx);
        boxBg.setStroke(Ui.dp(ctx, 1), 0x33FFFFFF);
        box.setBackground(boxBg);
        box.setElevation(Ui.dp(ctx, 6));

        // 顶部拖动条 + 关闭按钮
        FrameLayout bar = new FrameLayout(ctx);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 34));
        box.addView(bar, barLp);
        View grip = new View(ctx);
        GradientDrawable gripBg = Ui.round(0x80FFFFFF, 3, ctx);
        grip.setBackground(gripBg);
        FrameLayout.LayoutParams gripLp = new FrameLayout.LayoutParams(Ui.dp(ctx, 34), Ui.dp(ctx, 5));
        gripLp.gravity = Gravity.CENTER;
        bar.addView(grip, gripLp);

        ImageView close = new ImageView(ctx);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.TEXT2));
        close.setPadding(Ui.dp(ctx, 6), Ui.dp(ctx, 6), Ui.dp(ctx, 6), Ui.dp(ctx, 6));
        close.setBackground(Ui.borderlessRipple());
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(Ui.dp(ctx, 30), Ui.dp(ctx, 30));
        closeLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        bar.addView(close, closeLp);
        close.setOnClickListener(v -> MockService.stop(ctx));

        pad = new JoystickPad(ctx);
        box.addView(pad, new LinearLayout.LayoutParams(padSize, padSize));

        // 顶部区域拖动悬浮窗
        bar.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY;
            float downRawX, downRawY;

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
                }
                return false;
            }
        });

        root = box;
        lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        lp.gravity = Gravity.START | Gravity.TOP;
        lp.width = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        lp.x = Math.max(0, dm.widthPixels - Ui.dp(ctx, 190));
        lp.y = Math.max(Ui.dp(ctx, 80), dm.heightPixels / 4);
        wm.addView(root, lp);
    }

    private void detach() {
        try {
            if (root != null && root.getParent() != null) wm.removeView(root);
        } catch (Throwable ignored) {
        }
        root = null;
        pad = null;
    }

    /** 摇杆圆盘。 */
    private static class JoystickPad extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float thumbX, thumbY;
        private float cx, cy, maxR;
        private boolean touching;

        JoystickPad(Context c) {
            super(c);
            fill.setColor(0xFF26292E);
            stroke.setColor(0x40FFFFFF);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Ui.dp(c, 1));
            thumb.setColor(Ui.BLUE);
            mark.setColor(0xFFBDC1C6);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            cx = w / 2f;
            cy = h / 2f;
            maxR = Math.min(w, h) / 2f - Ui.dp(getContext(), 30);
            thumbX = cx;
            thumbY = cy;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float outer = Math.min(getWidth(), getHeight()) / 2f - Ui.dp(getContext(), 6);
            canvas.drawCircle(cx, cy, outer, fill);
            canvas.drawCircle(cx, cy, outer, stroke);
            // 四个方向的小刻度
            float r = outer - Ui.dp(getContext(), 11);
            canvas.drawCircle(cx, cy - r, Ui.dp(getContext(), 1.8f), mark);
            canvas.drawCircle(cx, cy + r, Ui.dp(getContext(), 1.8f), mark);
            canvas.drawCircle(cx - r, cy, Ui.dp(getContext(), 1.8f), mark);
            canvas.drawCircle(cx + r, cy, Ui.dp(getContext(), 1.8f), mark);
            // 摇杆帽
            float tr = Ui.dp(getContext(), 26);
            canvas.drawCircle(thumbX, thumbY + Ui.dp(getContext(), 1.5f), tr, markShadow());
            canvas.drawCircle(thumbX, thumbY, tr, thumb);
            Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
            white.setColor(Color.WHITE);
            canvas.drawCircle(thumbX, thumbY, Ui.dp(getContext(), 7), white);
            white.setColor(Ui.BLUE);
            canvas.drawCircle(thumbX, thumbY, Ui.dp(getContext(), 3.2f), white);
        }

        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);

        private Paint markShadow() {
            shadow.setColor(0x22000000);
            return shadow;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                    touching = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    float dx = e.getX() - cx, dy = e.getY() - cy;
                    float dist = (float) Math.hypot(dx, dy);
                    float clamped = Math.min(dist, maxR);
                    if (dist > 0.001f) {
                        thumbX = cx + dx / dist * clamped;
                        thumbY = cy + dy / dist * clamped;
                    }
                    float mag = Math.min(1f, dist / maxR);
                    if (mag < 0.07f) {
                        MockService.joyInput(0f, 0f);
                    } else {
                        float brng = (float) Math.toDegrees(Math.atan2(dx, -dy));
                        if (brng < 0) brng += 360f;
                        MockService.joyInput(mag, brng);
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    touching = false;
                    thumbX = cx;
                    thumbY = cy;
                    MockService.joyInput(0f, 0f);
                    invalidate();
                    return true;
            }
            return true;
        }
    }
}
