package com.navlab.dynamicnav;

import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.EnumMap;

/**
 * NavLab 内置线条图标。
 *
 * <p>图标在 24 × 24 的归一化坐标系中构建，绘制时按目标尺寸缩放。
 * 传入的 {@link Paint} 应为 STROKE 样式并开启圆角端点，{@code strokeWidth}
 * 使用 24 坐标系单位（推荐 1.95），实际线宽会随图标尺寸等比缩放。</p>
 */
public final class NavIcons {

    public enum Icon {
        HOME, COMPASS, BOOKMARK, USER, HEART, CALENDAR, SEARCH,
        /** 轻盈品牌图标（实心）：位置 / 路线 / 收藏 / 设置。 */
        PLACE, ROUTE, STAR, TUNE
    }

    private static final float VIEWPORT = 24f;
    private static final EnumMap<Icon, Path> PATHS = new EnumMap<>(Icon.class);

    static {
        PATHS.put(Icon.HOME, buildHome());
        PATHS.put(Icon.COMPASS, buildCompass());
        PATHS.put(Icon.BOOKMARK, buildBookmark());
        PATHS.put(Icon.USER, buildUser());
        PATHS.put(Icon.HEART, buildHeart());
        PATHS.put(Icon.CALENDAR, buildCalendar());
        PATHS.put(Icon.SEARCH, buildSearch());
        PATHS.put(Icon.PLACE, buildPlace());
        PATHS.put(Icon.ROUTE, buildRoute());
        PATHS.put(Icon.STAR, buildStar());
        PATHS.put(Icon.TUNE, buildTune());
    }

    private NavIcons() {
    }

    /** 实心图标需用 FILL 画笔绘制；线性图标用 STROKE 画笔。 */
    public static boolean isFilled(Icon icon) {
        return icon == Icon.PLACE || icon == Icon.ROUTE || icon == Icon.STAR || icon == Icon.TUNE;
    }

    /** 在 (centerX, centerY) 处绘制指定图标，size 为图标外接正方形边长（px）。 */
    public static void draw(Canvas canvas, Icon icon, float centerX, float centerY, float size, Paint paint) {
        Path path = PATHS.get(icon);
        if (path == null || size <= 0f) return;
        int save = canvas.save();
        float scale = size / VIEWPORT;
        canvas.translate(centerX - size / 2f, centerY - size / 2f);
        canvas.scale(scale, scale);
        canvas.drawPath(path, paint);
        canvas.restoreToCount(save);
    }

    private static Path buildHome() {
        Path p = new Path();
        p.moveTo(3.5f, 10.8f);
        p.lineTo(12f, 3.5f);
        p.lineTo(20.5f, 10.8f);
        p.lineTo(20.5f, 21f);
        p.lineTo(14.5f, 21f);
        p.lineTo(14.5f, 14.5f);
        p.lineTo(9.5f, 14.5f);
        p.lineTo(9.5f, 21f);
        p.lineTo(3.5f, 21f);
        p.close();
        return p;
    }

    private static Path buildCompass() {
        Path p = new Path();
        p.addCircle(12f, 12f, 8.8f, Path.Direction.CW);
        p.moveTo(15.8f, 8.2f);
        p.lineTo(13.6f, 13.6f);
        p.lineTo(8.2f, 15.8f);
        p.lineTo(10.4f, 10.4f);
        p.close();
        return p;
    }

    private static Path buildBookmark() {
        Path p = new Path();
        p.moveTo(6.5f, 21f);
        p.lineTo(6.5f, 4.5f);
        p.quadTo(6.5f, 3.5f, 7.5f, 3.5f);
        p.lineTo(16.5f, 3.5f);
        p.quadTo(17.5f, 3.5f, 17.5f, 4.5f);
        p.lineTo(17.5f, 21f);
        p.lineTo(12f, 16.8f);
        p.close();
        return p;
    }

    private static Path buildUser() {
        Path p = new Path();
        p.addCircle(12f, 8f, 4f, Path.Direction.CW);
        p.moveTo(4.5f, 21f);
        p.cubicTo(5.1f, 16.8f, 8.2f, 14.5f, 12f, 14.5f);
        p.cubicTo(15.8f, 14.5f, 18.9f, 16.8f, 19.5f, 21f);
        return p;
    }

    private static Path buildHeart() {
        Path p = new Path();
        p.moveTo(12f, 20.5f);
        p.cubicTo(10.5f, 19.2f, 4f, 15.2f, 4f, 9.6f);
        p.cubicTo(4f, 7.6f, 5.4f, 6.3f, 7.2f, 6.3f);
        p.cubicTo(9.2f, 6.3f, 11f, 7.5f, 12f, 9.2f);
        p.cubicTo(13f, 7.5f, 14.8f, 6.3f, 16.8f, 6.3f);
        p.cubicTo(18.6f, 6.3f, 20f, 7.6f, 20f, 9.6f);
        p.cubicTo(20f, 15.2f, 13.5f, 19.2f, 12f, 20.5f);
        p.close();
        return p;
    }

    private static Path buildCalendar() {
        Path p = new Path();
        RectF box = new RectF(3.5f, 5f, 20.5f, 20.5f);
        p.addRoundRect(box, 3f, 3f, Path.Direction.CW);
        p.moveTo(3.5f, 10f);
        p.lineTo(20.5f, 10f);
        p.moveTo(8f, 3f);
        p.lineTo(8f, 7f);
        p.moveTo(16f, 3f);
        p.lineTo(16f, 7f);
        p.moveTo(8f, 14f);
        p.lineTo(10f, 14f);
        p.moveTo(14f, 14f);
        p.lineTo(16f, 14f);
        p.moveTo(8f, 17.2f);
        p.lineTo(10f, 17.2f);
        return p;
    }

    private static Path buildSearch() {
        Path p = new Path();
        p.addCircle(11f, 11f, 7f, Path.Direction.CW);
        p.moveTo(16.5f, 16.5f);
        p.lineTo(21f, 21f);
        return p;
    }

    private static Path buildPlace() {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        p.moveTo(12f, 2f);
        p.cubicTo(8.13f, 2f, 5f, 5.13f, 5f, 9f);
        p.cubicTo(5f, 14.25f, 12f, 22f, 12f, 22f);
        p.cubicTo(12f, 22f, 19f, 14.25f, 19f, 9f);
        p.cubicTo(19f, 5.13f, 15.87f, 2f, 12f, 2f);
        p.close();
        p.moveTo(12f, 11.5f);
        p.cubicTo(10.62f, 11.5f, 9.5f, 10.38f, 9.5f, 9f);
        p.cubicTo(9.5f, 7.62f, 10.62f, 6.5f, 12f, 6.5f);
        p.cubicTo(13.38f, 6.5f, 14.5f, 7.62f, 14.5f, 9f);
        p.cubicTo(14.5f, 10.38f, 13.38f, 11.5f, 12f, 11.5f);
        return p;
    }

    private static Path buildRoute() {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        p.moveTo(19f, 15.18f);
        p.lineTo(19f, 7f);
        p.cubicTo(19f, 4.79f, 17.21f, 3f, 15f, 3f);
        p.cubicTo(12.79f, 3f, 11f, 4.79f, 11f, 7f);
        p.lineTo(11f, 17f);
        p.cubicTo(11f, 18.1f, 10.1f, 19f, 9f, 19f);
        p.cubicTo(7.9f, 19f, 7f, 18.1f, 7f, 17f);
        p.lineTo(7f, 8.82f);
        p.cubicTo(8.16f, 8.4f, 9f, 7.3f, 9f, 6f);
        p.cubicTo(9f, 4.34f, 7.66f, 3f, 6f, 3f);
        p.cubicTo(4.34f, 3f, 3f, 4.34f, 3f, 6f);
        p.cubicTo(3f, 7.3f, 3.84f, 8.4f, 5f, 8.82f);
        p.lineTo(5f, 17f);
        p.cubicTo(5f, 19.21f, 6.79f, 21f, 9f, 21f);
        p.cubicTo(11.21f, 21f, 13f, 19.21f, 13f, 17f);
        p.lineTo(13f, 7f);
        p.cubicTo(13f, 5.9f, 13.9f, 5f, 15f, 5f);
        p.cubicTo(16.1f, 5f, 17f, 5.9f, 17f, 7f);
        p.lineTo(17f, 15.18f);
        p.cubicTo(15.84f, 15.6f, 15f, 16.7f, 15f, 18f);
        p.cubicTo(15f, 19.66f, 16.34f, 21f, 18f, 21f);
        p.cubicTo(19.66f, 21f, 21f, 19.66f, 21f, 18f);
        p.cubicTo(21f, 16.7f, 20.16f, 15.6f, 19f, 15.18f);
        return p;
    }

    private static Path buildStar() {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        p.moveTo(12f, 17.27f);
        p.lineTo(18.18f, 21f);
        p.lineTo(16.54f, 13.97f);
        p.lineTo(22f, 9.24f);
        p.lineTo(14.81f, 8.63f);
        p.lineTo(12f, 2f);
        p.lineTo(9.19f, 8.63f);
        p.lineTo(2f, 9.24f);
        p.lineTo(7.46f, 13.97f);
        p.lineTo(5.82f, 21f);
        return p;
    }

    private static Path buildTune() {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        p.moveTo(3f, 17f);
        p.lineTo(3f, 19f);
        p.lineTo(9f, 19f);
        p.lineTo(9f, 17f);
        p.lineTo(3f, 17f);
        p.close();
        p.moveTo(3f, 5f);
        p.lineTo(3f, 7f);
        p.lineTo(13f, 7f);
        p.lineTo(13f, 5f);
        p.lineTo(3f, 5f);
        p.close();
        p.moveTo(13f, 21f);
        p.lineTo(13f, 19f);
        p.lineTo(21f, 19f);
        p.lineTo(21f, 17f);
        p.lineTo(13f, 17f);
        p.lineTo(13f, 15f);
        p.lineTo(11f, 15f);
        p.lineTo(11f, 21f);
        p.lineTo(13f, 21f);
        p.close();
        p.moveTo(7f, 9f);
        p.lineTo(7f, 11f);
        p.lineTo(3f, 11f);
        p.lineTo(3f, 13f);
        p.lineTo(7f, 13f);
        p.lineTo(7f, 15f);
        p.lineTo(9f, 15f);
        p.lineTo(9f, 9f);
        p.lineTo(7f, 9f);
        p.close();
        p.moveTo(21f, 13f);
        p.lineTo(21f, 11f);
        p.lineTo(11f, 11f);
        p.lineTo(11f, 13f);
        p.lineTo(21f, 13f);
        p.close();
        p.moveTo(15f, 9f);
        p.lineTo(17f, 9f);
        p.lineTo(17f, 7f);
        p.lineTo(21f, 7f);
        p.lineTo(21f, 5f);
        p.lineTo(17f, 5f);
        p.lineTo(17f, 3f);
        p.lineTo(15f, 3f);
        p.lineTo(15f, 9f);
        return p;
    }
}
