package dev.yingji.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.provider.Settings;

/** 引导类对话框（模拟位置应用设置、悬浮窗授权）。 */
public final class Help {
    private Help() {}

    public static final int REQ_LOCATION = 1001;

    public static void requestLocation(Activity a) {
        a.requestPermissions(new String[]{
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
    }

    /** 未授予定位权限时的引导。定位权限只用于启用系统模拟定位前台服务，不读取真实位置。 */
    public static void showLocationHelp(Activity a) {
        new AlertDialog.Builder(a)
                .setTitle("需要定位权限")
                .setMessage("定位权限在本机用于两件事：\n① 在地图上显示你的当前位置（蓝色圆点），并作为选点参考；\n② 启用系统“模拟定位”前台服务（Android 要求）。\n\n位置信息只在本机使用，不会保存、上传或分享给任何第三方。")
                .setPositiveButton("去授权", (d, w) -> requestLocation(a))
                .setNegativeButton("取消", null)
                .show();
    }

    /** 未设置模拟位置应用时的引导。 */
    public static void showMockHelp(Activity a) {
        new AlertDialog.Builder(a)
                .setTitle("还差一步：设为模拟位置应用")
                .setMessage("系统只允许“模拟位置信息应用”写入模拟坐标。\n\n开启步骤：\n1. 打开手机「设置 → 开发者选项」\n2. 找到并进入「选择模拟位置信息应用」\n3. 在列表中选择「轻盈」\n\n如果列表中没有「轻盈」，请确认安装的是最新版本；如果找不到开发者选项，可在「设置 → 关于手机」中连续点击版本号开启。")
                .setPositiveButton("去开发者选项", (d, w) -> {
                    try {
                        a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    } catch (Exception e) {
                        try {
                            a.startActivity(new Intent(Settings.ACTION_SETTINGS));
                        } catch (Exception ignored) {
                        }
                    }
                })
                .setNegativeButton("知道了", null)
                .show();
    }

    /** 未授予悬浮窗权限时的引导。 */
    public static void showOverlayHelp(Activity a) {
        new AlertDialog.Builder(a)
                .setTitle("需要悬浮窗权限")
                .setMessage("悬浮摇杆需要显示在其他应用上层。\n\n点击「去授权」后在列表中找到「轻盈」并允许显示在其他应用上层。")
                .setPositiveButton("去授权", (d, w) -> {
                    try {
                        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + a.getPackageName()));
                        a.startActivity(i);
                    } catch (Exception ignored) {
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
