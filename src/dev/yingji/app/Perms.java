package dev.yingji.app;

import android.content.Context;

/** 与模拟位置授权、悬浮窗相关的检查。本应用不检查也不申请任何定位权限。 */
public final class Perms {
    private Perms() {}

    /** 是否已被选为“模拟位置信息应用”（开发者选项 / 应用操作）。 */
    public static boolean canMock(Context c) {
        try {
            android.app.AppOpsManager am = (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (am == null) return false;
            int mode = am.checkOpNoThrow(android.app.AppOpsManager.OPSTR_MOCK_LOCATION,
                    android.os.Process.myUid(), c.getPackageName());
            return mode == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 是否已授予定位权限（仅用于启用模拟定位前台服务，应用不会读取真实位置）。 */
    public static boolean hasLocation(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    public static boolean canOverlay(Context c) {
        return android.provider.Settings.canDrawOverlays(c);
    }
}
