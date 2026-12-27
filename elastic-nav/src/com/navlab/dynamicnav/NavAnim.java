package com.navlab.dynamicnav;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import android.animation.TimeInterpolator;
import android.view.animation.PathInterpolator;

/** 库内部使用的动画与颜色小工具。 */
final class NavAnim {

    private NavAnim() {
    }

    /** 尊重系统「移除动画 / 动画时长缩放为 0」设置。 */
    static boolean animationsEnabled(Context context) {
        try {
            ContentResolver resolver = context.getContentResolver();
            return Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (Exception ignored) {
            return true;
        }
    }

    static TimeInterpolator cubic(float x1, float y1, float x2, float y2) {
        return new PathInterpolator(x1, y1, x2, y2);
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    static float lerp(float from, float to, float fraction) {
        return from + (to - from) * fraction;
    }

    static int blendColor(int from, int to, float fraction) {
        float t = clamp(fraction, 0f, 1f);
        int a = Math.round(lerp((from >>> 24) & 0xff, (to >>> 24) & 0xff, t));
        int r = Math.round(lerp((from >>> 16) & 0xff, (to >>> 16) & 0xff, t));
        int g = Math.round(lerp((from >>> 8) & 0xff, (to >>> 8) & 0xff, t));
        int b = Math.round(lerp(from & 0xff, to & 0xff, t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int withAlpha(int color, float alpha) {
        int a = Math.round(255f * clamp(alpha, 0f, 1f));
        return (color & 0x00ffffff) | (a << 24);
    }
}
