package dev.yingji.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 动态更新检查：从远端 update.json（动态更新的配置文件）读取最新版本信息，
 * 旧版本用户启动应用或手动点击“检查更新”即可收到提示，并可在应用内下载新安装包。
 * 发布新版本时只需上传新 APK 并修改 update.json，无需发版本客户端。
 */
public final class UpdateChecker {
    private UpdateChecker() {}

    /**
     * 远端更新配置地址（动态更新“数据库”）。指向本仓库 main 分支的 docs/update.json，发版时只需更新该文件。
     */
    public static final String UPDATE_URL = "https://raw.githubusercontent.com/yuyuyuyumin/qingying/main/docs/update.json";

    public static class Info {
        public int versionCode;
        public String versionName = "";
        public String apkUrl = "";
        public String notes = "";
        public boolean force = false;
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static BroadcastReceiver installReceiver;

    public static int currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return (int) pi.getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentVersionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "1.0.0" : pi.versionName;
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    /** 启动时调用：提示上次已下载完成的安装包，并静默检查更新。 */
    public static void onAppStart(Activity a) {
        long pending = Prefs.pendingDownloadId(a);
        if (pending > 0) promptInstall(a.getApplicationContext(), pending);
        check(a, false);
    }

    /** 设置页“检查更新”调用：无论有没有新版本都给出反馈。 */
    public static void checkManual(Activity a) {
        check(a, true);
    }

    private static void check(Activity a, boolean manual) {
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject(get(UPDATE_URL));
                Info info = new Info();
                info.versionCode = o.optInt("versionCode", 0);
                info.versionName = o.optString("versionName", "");
                info.apkUrl = o.optString("apkUrl", "");
                info.notes = o.optString("notes", "");
                info.force = o.optBoolean("force", false);
                boolean newer = info.versionCode > currentVersionCode(app) && !info.apkUrl.isEmpty();
                boolean skipped = !manual && !info.force && info.versionCode <= Prefs.skippedUpdateCode(app);
                MAIN.post(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    if (newer) {
                        if (!skipped) showUpdateDialog(a, info);
                    } else if (manual) {
                        Ui.snackbar(a, "当前已是最新版本（v" + currentVersionName(a) + "）");
                    }
                });
            } catch (Exception e) {
                if (manual) {
                    MAIN.post(() -> {
                        if (!a.isFinishing()) Ui.snackbar(a, "检查更新失败，请检查网络后重试");
                    });
                }
            }
        }).start();
    }

    private static String get(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(9000);
            conn.setRequestProperty("User-Agent", "QingyingUpdater/1.0 (Android)");
            conn.setRequestProperty("Cache-Control", "no-cache");
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            try (InputStream in = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void showUpdateDialog(Activity a, Info info) {
        String notes = info.notes == null || info.notes.isEmpty() ? "修复问题并优化体验。" : info.notes;
        String msg = notes + "\n\n当前版本 v" + currentVersionName(a) + "  →  v" + info.versionName;
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("发现新版本 v" + info.versionName)
                .setMessage(msg)
                .setPositiveButton("立即更新", (d, w) -> download(a, info));
        if (info.force) {
            b.setCancelable(false);
        } else {
            b.setNegativeButton("稍后", (d, w) -> Prefs.setSkippedUpdateCode(a, info.versionCode));
        }
        b.show();
    }

    private static void download(Activity a, Info info) {
        try {
            DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                openBrowser(a, info);
                return;
            }
            String fileName = "qingying-" + info.versionName + ".apk";
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(info.apkUrl));
            req.setTitle("轻盈 v" + info.versionName)
                    .setDescription("正在下载新版本安装包…")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            long id = dm.enqueue(req);
            Prefs.setPendingDownload(a.getApplicationContext(), id);
            registerInstallReceiver(a.getApplicationContext());
            Ui.snackbar(a, "已开始下载，完成后会提示安装");
        } catch (Exception e) {
            Ui.snackbar(a, "无法开始下载，正在改用浏览器打开");
            openBrowser(a, info);
        }
    }

    private static void openBrowser(Activity a, Info info) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)));
        } catch (Exception e) {
            Ui.snackbar(a, "没有可用的浏览器，请手动访问：\n" + info.apkUrl);
        }
    }

    private static void registerInstallReceiver(final Context app) {
        if (installReceiver != null) return;
        installReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
                long doneId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                long pending = Prefs.pendingDownloadId(app);
                if (pending <= 0 || doneId != pending) return;
                try {
                    app.unregisterReceiver(this);
                } catch (Exception ignored) {
                }
                installReceiver = null;
                promptInstall(app, doneId);
            }
        };
        IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(installReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(installReceiver, f);
            }
        } catch (Exception e) {
            installReceiver = null;
        }
    }

    /** 下载完成后拉起系统安装器；若未开启“安装未知应用”先引导授权（保留待处理 id，下次检测继续）。 */
    private static void promptInstall(Context app, long downloadId) {
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return;
        try {
            Cursor cur = dm.query(new DownloadManager.Query().setFilterById(downloadId));
            boolean ok = cur != null && cur.moveToFirst()
                    && cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL;
            if (cur != null) cur.close();
            if (!ok) {
                Prefs.clearPendingDownload(app);
                return;
            }
            if (Build.VERSION.SDK_INT >= 26 && !app.getPackageManager().canRequestPackageInstalls()) {
                try {
                    Intent s = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + app.getPackageName()));
                    s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    app.startActivity(s);
                } catch (Exception ignored) {
                }
                android.widget.Toast.makeText(app, "请允许「轻盈」安装应用，然后再次点击检查更新完成安装",
                        android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(dm.getUriForDownloadedFile(downloadId), "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            app.startActivity(install);
            Prefs.clearPendingDownload(app);
        } catch (Exception e) {
            // 系统安装器不可用时保留待处理记录，用户仍可通过下载完成通知或“下载”目录手动安装
        }
    }
}
