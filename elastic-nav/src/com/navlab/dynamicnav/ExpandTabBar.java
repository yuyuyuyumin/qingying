package com.navlab.dynamicnav;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.animation.TimeInterpolator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 03 弹性伸缩。
 *
 * <p>选中项展开为「图标 + 文字」，其余项收起为纯图标。每一项的宽度由
 * 收起宽度与实测标签宽度决定；切换时新旧选中项分别做 0↔1 的伸缩插值，
 * 因为条目在容器内整体居中，相邻条目的位置会随宽度同步流动。</p>
 */
public class ExpandTabBar extends View {

    /** 一个导航项：图标 + 简短标签（建议 2–4 个汉字）。 */
    public static final class Item {
        public final String label;
        public final NavIcons.Icon icon;

        public Item(String label, NavIcons.Icon icon) {
            this.label = label == null ? "" : label;
            this.icon = icon == null ? NavIcons.Icon.HOME : icon;
        }
    }

    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint focusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int touchSlop;

    private final List<Item> items = new ArrayList<>();
    private float[] labelWidths = new float[0];
    private float[] extraWidths = new float[0];

    private int selectedIndex = 0;
    private int idleColor = 0xff6c7e72;
    private int activeBgColor = 0xff173f2b;
    private int activeContentColor = 0xfff7faf5;

    private float collapsedPx;
    private float barHeightPx;
    private float iconSizePx;
    private float gapPx;
    private float labelGapPx;
    private float textSizePx;

    private boolean stretchToFill = false;
    private int activeStrokeColor = 0;
    private float activeStrokeWidthPx = 0f;
    private int durationMs = 560;
    private TimeInterpolator interpolator = NavAnim.cubic(0.22f, 1f, 0.36f, 1f);
    private ValueAnimator animator;
    private int fromIndex = 0;
    private float fraction = 1f;

    private OnNavItemSelectedListener listener;

    private boolean pointerDown;
    private float downX;
    private float downY;
    private final MagneticScrub magnetic;

    public ExpandTabBar(Context context) {
        this(context, null);
    }

    public ExpandTabBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ExpandTabBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);

        pillPaint.setStyle(Paint.Style.FILL);
        pillStrokePaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setStrokeWidth(1.95f);
        fillIconPaint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.LEFT);
        focusPaint.setStyle(Paint.Style.STROKE);
        focusPaint.setStrokeWidth(dp(2f));
        focusPaint.setColor(0x66ff5a2a);

        collapsedPx = dp(46f);
        barHeightPx = dp(46f);
        iconSizePx = dp(21f);
        gapPx = dp(5f);
        labelGapPx = dp(5f);
        textSizePx = sp(13.5f);
        textPaint.setTextSize(textSizePx);

        magnetic = new MagneticScrub(this, new MagneticScrub.Callback() {
            @Override
            public void onMagneticPosition(float position, float velocity, boolean dragging) {
                invalidate();
            }

            @Override
            public void onMagneticTarget(int targetIndex) {
                if (items.isEmpty()) return;
                int next = clampIndex(targetIndex);
                boolean changed = next != selectedIndex;
                selectedIndex = next;
                updateContentDescription();
                if (changed && listener != null) listener.onNavItemSelected(selectedIndex, items.get(selectedIndex).label);
            }

            @Override
            public void onMagneticSettled(int targetIndex) {
                if (items.isEmpty()) return;
                selectedIndex = clampIndex(targetIndex);
                fromIndex = selectedIndex;
                fraction = 1f;
                updateContentDescription();
                invalidate();
            }

            @Override
            public void onMagneticTap(float x, float y) {
                int hit = findItemAt(x);
                if (hit >= 0) {
                    select(hit);
                    performClick();
                }
            }
        });
        magnetic.setSpringConfig(380f, 0.76f);
    }

    // ------------------------------------------------------------------
    // 公开 API
    // ------------------------------------------------------------------

    public void setItems(Item... values) {
        setItems(values == null ? null : Arrays.asList(values));
    }

    public void setItems(List<Item> values) {
        magnetic.cancel();
        cancelAnimator();
        items.clear();
        if (values != null) {
            for (Item value : values) {
                if (value != null) items.add(value);
            }
        }
        if (selectedIndex >= items.size()) selectedIndex = Math.max(0, items.size() - 1);
        fromIndex = selectedIndex;
        fraction = 1f;
        rebuildMetrics();
        updateContentDescription();
        requestLayout();
        invalidate();
    }

    public int getItemCount() {
        return items.size();
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    /** 无动画、无回调地设置当前项。 */
    public void setSelectedIndex(int index) {
        if (items.isEmpty()) return;
        selectedIndex = clampIndex(index);
        magnetic.cancel();
        cancelAnimator();
        fromIndex = selectedIndex;
        fraction = 1f;
        updateContentDescription();
        invalidate();
    }

    /** 带动画并回调的切换。 */
    public void select(int index) {
        select(index, true, true);
    }

    public void select(int index, boolean animate, boolean notify) {
        if (items.isEmpty()) return;
        boolean wasMagnetic = magnetic.isActive();
        magnetic.cancel();
        int next = clampIndex(index);
        if (next == selectedIndex && !wasMagnetic) return;
        if (wasMagnetic) {
            selectedIndex = next;
            fromIndex = next;
            fraction = 1f;
            updateContentDescription();
            invalidate();
            if (notify && listener != null) listener.onNavItemSelected(selectedIndex, items.get(selectedIndex).label);
            return;
        }

        int previous = selectedIndex;
        if (animator != null) {
            cancelAnimator();
            fromIndex = previous;
            fraction = 1f;
        }
        selectedIndex = next;
        updateContentDescription();

        if (animate && NavAnim.animationsEnabled(getContext()) && isAttachedToWindow()
                && getWidth() > 0 && durationMs > 0) {
            startExpandAnimation(previous, next);
        } else {
            fromIndex = next;
            fraction = 1f;
            invalidate();
        }

        if (notify && listener != null) listener.onNavItemSelected(selectedIndex, items.get(selectedIndex).label);
    }

    public void setOnNavItemSelectedListener(OnNavItemSelectedListener listener) {
        this.listener = listener;
    }

    /** 是否开启横向推拉伸缩手势（默认开启）：相邻标签随指尖位置此消彼长。 */
    public void setMagneticEnabled(boolean enabled) {
        magnetic.setEnabled(enabled);
        if (!enabled) {
            fromIndex = selectedIndex;
            fraction = 1f;
            invalidate();
        }
    }

    public boolean isMagneticEnabled() {
        return magnetic.isEnabled();
    }

    public boolean isMagneticActive() {
        return magnetic.isActive();
    }

    public void setMagneticSpringConfig(float stiffness, float dampingRatio) {
        magnetic.setSpringConfig(stiffness, dampingRatio);
    }

    /** 是否在容器比内容宽时把剩余空间均分给每一项（铺满模式）。 */
    public void setStretchToFill(boolean stretch) {
        if (this.stretchToFill == stretch) return;
        this.stretchToFill = stretch;
        invalidate();
    }

    /** 选中胶囊描边（颜色为 0 或宽度 <= 0 表示不描边）。 */
    public void setActiveStroke(int color, float widthDp) {
        this.activeStrokeColor = color;
        this.activeStrokeWidthPx = widthDp <= 0f ? 0f : dp(widthDp);
        invalidate();
    }

    public void setColors(int idleColor, int activeBgColor, int activeContentColor) {
        this.idleColor = idleColor;
        this.activeBgColor = activeBgColor;
        this.activeContentColor = activeContentColor;
        invalidate();
    }

    public void setCollapsedWidthDp(float widthDp) {
        this.collapsedPx = dp(Math.max(28f, widthDp));
        rebuildMetrics();
        requestLayout();
        invalidate();
    }

    public void setBarHeightDp(float heightDp) {
        this.barHeightPx = dp(Math.max(28f, heightDp));
        requestLayout();
    }

    public void setIconSizeDp(float sizeDp) {
        this.iconSizePx = dp(Math.max(12f, sizeDp));
        invalidate();
    }

    public void setGapDp(float gapDp) {
        this.gapPx = dp(Math.max(0f, gapDp));
        requestLayout();
        invalidate();
    }

    public void setLabelGapDp(float gapDp) {
        this.labelGapPx = dp(Math.max(0f, gapDp));
        rebuildMetrics();
        requestLayout();
        invalidate();
    }

    public void setTextSizeSp(float sizeSp) {
        this.textSizePx = sp(Math.max(8f, sizeSp));
        textPaint.setTextSize(textSizePx);
        rebuildMetrics();
        requestLayout();
        invalidate();
    }

    public void setMotion(int durationMs, TimeInterpolator interpolator) {
        this.durationMs = Math.max(0, Math.min(2000, durationMs));
        if (interpolator != null) this.interpolator = interpolator;
    }

    public void setEase(float x1, float y1, float x2, float y2) {
        this.interpolator = NavAnim.cubic(x1, y1, x2, y2);
    }

    // ------------------------------------------------------------------
    // 测量与动画
    // ------------------------------------------------------------------

    private void rebuildMetrics() {
        int count = items.size();
        labelWidths = new float[count];
        extraWidths = new float[count];
        for (int i = 0; i < count; i++) {
            labelWidths[i] = textPaint.measureText(items.get(i).label);
            extraWidths[i] = labelGapPx + labelWidths[i];
        }
        if (selectedIndex >= count) selectedIndex = Math.max(0, count - 1);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int count = items.size();
        float content = 0f;
        for (int i = 0; i < count; i++) {
            content += collapsedPx + (i == selectedIndex ? extraWidths[i] : 0f);
        }
        if (count > 1) content += gapPx * (count - 1);
        int desiredWidth = (int) Math.ceil(getPaddingLeft() + getPaddingRight() + content);
        int desiredHeight = (int) Math.ceil(getPaddingTop() + getPaddingBottom() + barHeightPx);
        setMeasuredDimension(resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec));
    }

    private void startExpandAnimation(int from, int to) {
        cancelAnimator();
        fromIndex = from;
        fraction = 0f;
        ValueAnimator valueAnimator = ValueAnimator.ofFloat(0f, 1f);
        valueAnimator.setDuration(durationMs);
        valueAnimator.setInterpolator(interpolator);
        valueAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                fraction = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        valueAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator != animation) return;
                animator = null;
                fraction = 1f;
                fromIndex = selectedIndex;
                invalidate();
            }
        });
        animator = valueAnimator;
        valueAnimator.start();
    }

    private void cancelAnimator() {
        if (animator != null) {
            ValueAnimator running = animator;
            animator = null;
            running.cancel();
        }
    }

    private float stateAt(int index) {
        if (items.isEmpty()) return 0f;
        if (magnetic.isActive()) {
            float distance = Math.abs(index - magnetic.getPosition());
            float t = NavAnim.clamp(1f - distance, 0f, 1f);
            return t * t * (3f - 2f * t);
        }
        if (fromIndex == selectedIndex) return index == selectedIndex ? 1f : 0f;
        float f = NavAnim.clamp(fraction, 0f, 1f);
        if (index == selectedIndex) return f;
        if (index == fromIndex) return 1f - f;
        return 0f;
    }

    private void updateContentDescription() {
        if (items.isEmpty()) {
            setContentDescription(null);
        } else {
            setContentDescription("底部导航，当前：" + items.get(selectedIndex).label + "，共 " + items.size() + " 项");
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int count = items.size();
        if (count == 0) return;

        float width = getWidth();
        float contentTop = getPaddingTop();
        float centerY = contentTop + barHeightPx * 0.5f;
        float radius = barHeightPx * 0.5f;

        float[] states = new float[count];
        float total = 0f;
        for (int i = 0; i < count; i++) {
            states[i] = stateAt(i);
            total += collapsedPx + extraWidths[i] * states[i];
        }
        if (count > 1) total += gapPx * (count - 1);

        float availW = width - getPaddingLeft() - getPaddingRight();
        float slack = stretchToFill && availW > total ? availW - total : 0f;
        float extraEach = slack > 0f ? slack / count : 0f;
        float x = getPaddingLeft() + (slack > 0f ? 0f : (availW - total) * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textBaseline = centerY - (fm.ascent + fm.descent) * 0.5f;

        for (int i = 0; i < count; i++) {
            float s = states[i];
            float itemWidth = collapsedPx + extraWidths[i] * s + extraEach;
            float itemLeft = x;
            float itemRight = x + itemWidth;

            if (s > 0.002f) {
                pillPaint.setColor(activeBgColor);
                pillPaint.setAlpha(Math.round(255f * NavAnim.clamp(s, 0f, 1f)));
                rect.set(itemLeft, contentTop, itemRight, contentTop + barHeightPx);
                canvas.drawRoundRect(rect, radius, radius, pillPaint);
                if (activeStrokeColor != 0 && activeStrokeWidthPx > 0f) {
                    float half = activeStrokeWidthPx * 0.5f;
                    pillStrokePaint.setStrokeWidth(activeStrokeWidthPx);
                    pillStrokePaint.setColor(activeStrokeColor);
                    pillStrokePaint.setAlpha(Math.round(((activeStrokeColor >>> 24) & 0xFF) * NavAnim.clamp(s, 0f, 1f)));
                    rect.inset(half, half);
                    canvas.drawRoundRect(rect, radius - half, radius - half, pillStrokePaint);
                }
            }

            float labelBoxWidth = extraWidths[i] * s;
            float groupWidth = iconSizePx + labelBoxWidth;
            float groupLeft = itemLeft + (itemWidth - groupWidth) * 0.5f;
            float iconCenterX = groupLeft + iconSizePx * 0.5f;

            int iconColor = NavAnim.blendColor(idleColor, activeContentColor, s);
            Paint iconBrush = NavIcons.isFilled(items.get(i).icon) ? fillIconPaint : iconPaint;
            iconBrush.setColor(iconColor);
            iconBrush.setAlpha(255);
            NavIcons.draw(canvas, items.get(i).icon, iconCenterX, centerY, iconSizePx, iconBrush);

            if (s > 0.01f) {
                textPaint.setColor(activeContentColor);
                textPaint.setAlpha(Math.round(255f * NavAnim.clamp(s, 0f, 1f)));
                float textX = groupLeft + iconSizePx + labelGapPx * s;
                canvas.drawText(items.get(i).label, textX, textBaseline, textPaint);
            }

            x = itemRight + gapPx;
        }

        if (isFocused() && !isInTouchMode()) {
            rect.set(dp(1.5f), contentTop - dp(1f), width - dp(1.5f), contentTop + barHeightPx + dp(1f));
            float focusRadius = radius + dp(1f);
            canvas.drawRoundRect(rect, focusRadius, focusRadius, focusPaint);
        }
    }

    // ------------------------------------------------------------------
    // 触摸与键盘
    // ------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || items.isEmpty()) return false;
        if (magnetic.isEnabled()) {
            float span = getWidth() > 0 ? getWidth() / Math.max(1, items.size()) : dp(52f);
            if (magnetic.onTouchEvent(event, span, items.size(), selectedIndex)) return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pointerDown = true;
                downX = event.getX();
                downY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pointerDown && (Math.abs(event.getY() - downY) > touchSlop
                        || Math.abs(event.getX() - downX) > touchSlop * 3f)) {
                    pointerDown = false;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (pointerDown) {
                    pointerDown = false;
                    int hit = findItemAt(event.getX());
                    if (hit >= 0) {
                        select(hit);
                        performClick();
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pointerDown = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private int findItemAt(float touchX) {
        int count = items.size();
        if (count == 0) return -1;
        float[] states = new float[count];
        float total = 0f;
        for (int i = 0; i < count; i++) {
            states[i] = stateAt(i);
            total += collapsedPx + extraWidths[i] * states[i];
        }
        if (count > 1) total += gapPx * (count - 1);
        float width = getWidth();
        float availW = width - getPaddingLeft() - getPaddingRight();
        float slack = stretchToFill && availW > total ? availW - total : 0f;
        float extraEach = slack > 0f ? slack / count : 0f;
        float x = getPaddingLeft() + (slack > 0f ? 0f : (availW - total) * 0.5f);
        int best = -1;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            float itemWidth = collapsedPx + extraWidths[i] * states[i] + extraEach;
            float center = x + itemWidth * 0.5f;
            if (touchX >= x - gapPx * 0.5f && touchX <= x + itemWidth + gapPx * 0.5f) {
                float distance = Math.abs(touchX - center);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = i;
                }
            }
            x += itemWidth + gapPx;
        }
        return best;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (items.isEmpty()) return super.onKeyDown(keyCode, event);
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            select((selectedIndex + 1) % items.size());
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            select((selectedIndex - 1 + items.size()) % items.size());
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            performClick();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        magnetic.cancel();
        fromIndex = selectedIndex;
        fraction = 1f;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        magnetic.cancel();
        pointerDown = false;
        if (animator != null) {
            cancelAnimator();
            fraction = 1f;
            fromIndex = selectedIndex;
        }
    }

    private int clampIndex(int index) {
        if (items.isEmpty()) return 0;
        return Math.max(0, Math.min(items.size() - 1, index));
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }
}
