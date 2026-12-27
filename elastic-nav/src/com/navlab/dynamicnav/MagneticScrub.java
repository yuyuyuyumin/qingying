package com.navlab.dynamicnav;

import android.content.Context;
import android.view.Choreographer;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * 包内共享的横向磁吸拖拽引擎（供 SlidingTabView 与 ExpandTabBar 复用）。
 *
 * <p>负责水平手势仲裁（让位纵向滚动）、相对位移积分、两端橡皮筋阻尼、跨项触觉反馈，
 * 以及松手后的速度前瞻 + 弹簧回吸。宿主通过回调拿到连续位置（项索引，0..count-1）
 * 来驱动各自的材质动画：胶囊拉伸、面板跟手或相邻项「此消彼长」。</p>
 */
final class MagneticScrub {

    interface Callback {
        /** 拖拽中（dragging=true）或弹簧回吸中（dragging=false）输出连续位置与速度（项/秒）。 */
        void onMagneticPosition(float position, float velocity, boolean dragging);

        /** 松手确定目标项时回调一次：宿主更新 selectedIndex、无障碍描述并对外派发选中回调，但不启动自身位移动画。 */
        void onMagneticTarget(int targetIndex);

        /** 弹簧完全落定（或减弱动效下立即落定）时回调：宿主恢复精确离散绘制状态。 */
        void onMagneticSettled(int targetIndex);

        /** 未构成拖拽的轻点：宿主走原有命中与 select(hit) 流程。 */
        void onMagneticTap(float x, float y);
    }

    private static final float RUBBER_BAND = 0.38f;
    private static final float MAX_FRAME_SECONDS = 0.032f;
    private static final int SUBSTEPS_PER_SECOND = 240;

    private final View view;
    private final Callback callback;
    private final int touchSlop;

    private boolean enabled = true;
    private float stiffness = 380f;
    private float dampingRatio = 0.80f;
    private float lookaheadSeconds = 0.13f;

    private boolean pointerDown;
    private boolean dragging;
    private boolean springing;

    private float downX;
    private float downY;
    private float lastX;
    private long lastTimeMs;
    private float rawPos;
    private float pos;
    private float vel;
    private float springTarget;
    private int lastHapticIndex = -1;
    private long lastFrameNanos;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!springing) return;
            advance(frameTimeNanos);
        }
    };

    MagneticScrub(View view, Callback callback) {
        this.view = view;
        this.callback = callback;
        Context context = view.getContext();
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (!enabled) cancel();
    }

    boolean isEnabled() {
        return enabled;
    }

    void setSpringConfig(float stiffness, float dampingRatio) {
        this.stiffness = NavAnim.clamp(stiffness, 80f, 1600f);
        this.dampingRatio = NavAnim.clamp(dampingRatio, 0.3f, 1.2f);
    }

    void setLookaheadSeconds(float seconds) {
        this.lookaheadSeconds = NavAnim.clamp(seconds, 0f, 0.35f);
    }

    /** 是否处于横向拖拽或弹簧回吸状态（此期间宿主应按连续位置绘制）。 */
    boolean isActive() {
        return dragging || springing;
    }

    boolean isDragging() {
        return dragging;
    }

    float getPosition() {
        return pos;
    }

    /** 静默停止并复位内部状态（不触发回调），由宿主负责把画面切回离散状态。 */
    void cancel() {
        pointerDown = false;
        dragging = false;
        springing = false;
        vel = 0f;
        stopSpringFrames();
        disallowParentIntercept(false);
    }

    boolean onTouchEvent(MotionEvent event, float itemSpanPx, int itemCount, int selectedIndex) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                if (springing) {
                    // 手指再次按下时接住正在回吸的胶囊，不跳回离散位置。
                    pos = this.pos;
                    rawPos = pos;
                } else {
                    pos = selectedIndex;
                    rawPos = pos;
                }
                stopSpringFrames();
                springing = false;
                vel = 0f;
                pointerDown = true;
                dragging = false;
                downX = lastX = event.getX();
                downY = event.getY();
                lastTimeMs = event.getEventTime();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!pointerDown) return false;
                float totalDx = event.getX() - downX;
                float totalDy = event.getY() - downY;
                if (!dragging) {
                    if (!enabled) return true;
                    if (Math.abs(totalDy) > touchSlop * 1.6f && Math.abs(totalDy) > Math.abs(totalDx) * 1.2f) {
                        // 明确纵向意图：交还外层滚动容器。
                        pointerDown = false;
                        disallowParentIntercept(false);
                        return true;
                    }
                    if (Math.abs(totalDx) > touchSlop && Math.abs(totalDx) > Math.abs(totalDy)) {
                        dragging = true;
                        springing = false;
                        rawPos = pos = selectedIndex;
                        vel = 0f;
                        lastX = event.getX();
                        lastTimeMs = event.getEventTime();
                        lastHapticIndex = Math.round(pos);
                        disallowParentIntercept(true);
                    }
                }
                if (dragging) {
                    if (itemSpanPx <= 0f) itemSpanPx = Math.max(1f, view.getWidth() * 0.25f);
                    float nowX = event.getX();
                    long nowMs = event.getEventTime();
                    float stepX = nowX - lastX;
                    float dt = Math.max(0.004f, (nowMs - lastTimeMs) / 1000f);
                    lastX = nowX;
                    lastTimeMs = nowMs;

                    float deltaPos = stepX / itemSpanPx;
                    rawPos += deltaPos;
                    float instVel = deltaPos / dt;
                    vel = vel * 0.45f + instVel * 0.55f;
                    pos = rubberBand(rawPos, itemCount);
                    int roundIndex = Math.round(pos);
                    if (roundIndex != lastHapticIndex) {
                        lastHapticIndex = roundIndex;
                        if (NavAnim.animationsEnabled(view.getContext())) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        }
                    }
                    callback.onMagneticPosition(pos, vel, true);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!pointerDown) return false;
                pointerDown = false;
                disallowParentIntercept(false);
                if (dragging) {
                    dragging = false;
                    int count = itemCount;
                    float projected = pos + NavAnim.clamp(vel * lookaheadSeconds, -1.2f, 1.2f);
                    int target = Math.max(0, Math.min(count - 1, Math.round(projected)));
                    springTarget = target;
                    vel = NavAnim.clamp(vel, -14f, 14f);
                    if (!NavAnim.animationsEnabled(view.getContext()) || !view.isAttachedToWindow()) {
                        springing = false;
                        pos = target;
                        vel = 0f;
                        callback.onMagneticPosition(pos, 0f, false);
                        callback.onMagneticTarget(target);
                        callback.onMagneticSettled(target);
                    } else {
                        springing = true;
                        callback.onMagneticTarget(target);
                        startSpringFrames();
                    }
                } else if (Math.abs(event.getX() - downX) <= touchSlop * 1.5f
                        && Math.abs(event.getY() - downY) <= touchSlop * 1.5f) {
                    callback.onMagneticTap(event.getX(), event.getY());
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (!pointerDown && !dragging) return false;
                pointerDown = false;
                disallowParentIntercept(false);
                if (dragging) {
                    dragging = false;
                    springTarget = selectedIndex;
                    vel = NavAnim.clamp(vel, -10f, 10f);
                    if (!NavAnim.animationsEnabled(view.getContext()) || !view.isAttachedToWindow()) {
                        springing = false;
                        pos = springTarget;
                        vel = 0f;
                        callback.onMagneticPosition(pos, 0f, false);
                        callback.onMagneticSettled(selectedIndex);
                    } else {
                        springing = true;
                        startSpringFrames();
                    }
                }
                return true;
            }
            default:
                return false;
        }
    }

    private float rubberBand(float raw, int count) {
        float max = Math.max(0, count - 1);
        float value = raw;
        if (raw < 0f) value = raw * RUBBER_BAND;
        else if (raw > max) value = max + (raw - max) * RUBBER_BAND;
        return NavAnim.clamp(value, -0.45f, max + 0.45f);
    }

    private void startSpringFrames() {
        stopSpringFrames();
        lastFrameNanos = 0L;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void stopSpringFrames() {
        Choreographer.getInstance().removeFrameCallback(frameCallback);
    }

    private void advance(long frameTimeNanos) {
        if (lastFrameNanos == 0L) lastFrameNanos = frameTimeNanos;
        float dt = (float) (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = frameTimeNanos;
        dt = NavAnim.clamp(dt, 0f, MAX_FRAME_SECONDS);

        float k = stiffness;
        float c = 2f * dampingRatio * (float) Math.sqrt(k);
        int steps = Math.max(1, (int) Math.ceil(dt * SUBSTEPS_PER_SECOND));
        float h = dt / steps;
        for (int s = 0; s < steps; s++) {
            float accel = -k * (pos - springTarget) - c * vel;
            vel += accel * h;
            pos += vel * h;
        }

        boolean settled = Math.abs(pos - springTarget) < 0.0018f && Math.abs(vel) < 0.04f;
        if (settled) {
            springing = false;
            pos = springTarget;
            vel = 0f;
            stopSpringFrames();
            callback.onMagneticPosition(pos, 0f, false);
            callback.onMagneticSettled((int) springTarget);
        } else {
            callback.onMagneticPosition(pos, vel, false);
        }
    }

    private void disallowParentIntercept(boolean disallow) {
        if (view.getParent() != null) {
            view.getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }
}
