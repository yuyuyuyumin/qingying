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
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 动态更新检查（多线路版）：
 * 1. 并发尝试 GitHub Raw / GitHub API / 网页直链 / jsDelivr 多个节点读取 update.json，哪条通用哪条，适配国内网络；
 * 2. 下载 APK 支持备用线路，失败自动切换下一条重试；
 * 3. 启动静默检查失败 12 秒后自动重试一次；手动检查给出“正在检查 / 已是最新 / 失败原因”反馈。
 */
public final class UpdateChecker {
    private UpdateChecker() {}

    private static final String TAG = "QingyingUpdate";
    private static final String OWNER = "yuyuyuyumin";
    private static final String REPO = "qingying";
    private static final String DOC_PATH = "docs/update.json";
    private static final int TOTAL_FETCH_TIMEOUT_MS = 6500;

    /**
     * 更新配置的多条获取线路：raw 域名（部分网络下 HTTPS 可能被重置）→ GitHub API 原始内容 →
     * 网页 raw 跳转 → jsDelivr 双节点（Fastly / Gcore）。任一条返回合法 JSON 即采用。
     */
    private static final String[][] CONFIG_SOURCES = {
            {"raw", "https://raw.githubusercontent.com/" + OWNER + "/" + REPO + "/main/" + DOC_PATH, null},
            {"api", "https://api.github.com/repos/" + OWNER + "/" + REPO + "/contents/" + DOC_PATH + "?ref=main", "application/vnd.github.raw"},
            {"github", "https://github.com/" + OWNER + "/" + REPO + "/raw/main/" + DOC_PATH, null},
            {"jsdelivr-fastly", "https://fastly.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/" + DOC_PATH, null},
            {"jsdelivr-gcore", "https://gcore.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/" + DOC_PATH, null},
    };

    public static class Info {
        public int versionCode;
        public String versionName = "";
        public String apkUrl = "";
        public String notes = "";
        public boolean force = false;
        public final List<String> apkMirrors = new ArrayList<>();
    }

    private static final class FetchResult {
        Info info;
        String source;
        String detail;
        String error;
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

    /** 启动时调用：恢复上次中断的下载安装流程，并静默检查更新。 */
    public static void onAppStart(Activity a) {
        resumePending(a.getApplicationContext());
        check(a, false, false);
    }

    /** 回到前台时调用：例如去系统设置开启“安装未知应用”后返回，继续拉起安装。 */
    public static void onForeground(Activity a) {
        resumePending(a.getApplicationContext());
    }

    /** 设置页“检查更新”调用：无论有没有新版本都给出反馈。 */
    public static void checkManual(Activity a) {
        Ui.snackbar(a, "正在检查更新…");
        check(a, true, false);
    }

    private static void check(final Activity a, final boolean manual, final boolean retried) {
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            FetchResult fr = fetchInfo();
            if (fr.info == null) {
                Log.w(TAG, "update check failed: " + fr.detail);
                MAIN.post(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    if (manual) {
                        Ui.snackbar(a, "检查更新失败：" + fr.error);
                    } else if (!retried) {
                        // 启动时静默检查失败：12 秒后自动重试一次，兼顾网络刚恢复的情况
                        MAIN.postDelayed(() -> {
                            if (!a.isFinishing() && !a.isDestroyed()) check(a, false, true);
                        }, 12000);
                    }
                });
                return;
            }
            final Info info = fr.info;
            boolean newer = info.versionCode > currentVersionCode(app) && !info.apkUrl.isEmpty();
            boolean skipped = !manual && !info.force && info.versionCode <= Prefs.skippedUpdateCode(app);
            Log.i(TAG, "update check ok via " + fr.source + ": latest=" + info.versionName
                    + "(" + info.versionCode + ") current=" + currentVersionName(app) + " newer=" + newer);
            MAIN.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (newer) {
                    if (!skipped) showUpdateDialog(a, info);
                } else if (manual) {
                    Ui.snackbar(a, "当前已是最新版本（v" + currentVersionName(a) + "）");
                }
            });
        }, "update-check").start();
    }

    // ---------------- 多线路读取 update.json ----------------

    private static FetchResult fetchInfo() {
        int n = CONFIG_SOURCES.length;
        ExecutorService pool = Executors.newFixedThreadPool(n, r -> {
            Thread t = new Thread(r, "update-mirror");
            t.setDaemon(true);
            return t;
        });
        ExecutorCompletionService<Object[]> ecs = new ExecutorCompletionService<>(pool);
        for (int i = 0; i < n; i++) {
            final String name = CONFIG_SOURCES[i][0];
            final String url = CONFIG_SOURCES[i][1];
            final String accept = CONFIG_SOURCES[i][2];
            ecs.submit(() -> {
                try {
                    return new Object[]{name, parseInfo(get(url, accept))};
                } catch (Throwable e) {
                    return new Object[]{name, e};
                }
            });
        }
        long deadline = android.os.SystemClock.elapsedRealtime() + TOTAL_FETCH_TIMEOUT_MS;
        StringBuilder detail = new StringBuilder();
        FetchResult fr = new FetchResult();
        try {
            for (int i = 0; i < n; i++) {
                long left = deadline - android.os.SystemClock.elapsedRealtime();
                if (left <= 0) break;
                Future<Object[]> f = ecs.poll(left, TimeUnit.MILLISECONDS);
                if (f == null) break;
                Object[] r = f.get();
                if (r[1] instanceof Info) {
                    fr.info = (Info) r[1];
                    fr.source = String.valueOf(r[0]);
                    return fr;
                }
                if (detail.length() > 0) detail.append("; ");
                detail.append(r[0]).append(": ").append(brief((Throwable) r[1]));
            }
        } catch (Exception e) {
            if (detail.length() > 0) detail.append("; ");
            detail.append(brief(e));
        } finally {
            pool.shutdownNow();
        }
        fr.error = "多条线路均连接失败，请检查网络后重试";
        fr.detail = detail.length() == 0 ? "timeout" : detail.toString();
        return fr;
    }

    private static String brief(Throwable e) {
        if (e == null) return "unknown";
        String m = e.getMessage();
        String t = e.getClass().getSimpleName();
        return m == null ? t : t + "(" + m + ")";
    }

    private static Info parseInfo(String body) throws Exception {
        if (body == null) throw new IOException("empty body");
        JSONObject o = new JSONObject(body.trim());
        Info info = new Info();
        info.versionCode = o.optInt("versionCode", 0);
        if (info.versionCode <= 0) throw new IOException("bad versionCode");
        info.versionName = o.optString("versionName", "");
        info.apkUrl = o.optString("apkUrl", "");
        info.notes = o.optString("notes", "");
        info.force = o.optBoolean("force", false);
        JSONArray mirrors = o.optJSONArray("apkMirrors");
        if (mirrors != null) {
            for (int i = 0; i < mirrors.length(); i++) {
                String m = mirrors.optString(i, "").trim();
                if (!m.isEmpty()) info.apkMirrors.add(m);
            }
        }
        return info;
    }

    private static String get(String urlStr, String accept) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(4500);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "QingyingUpdater/1.1 (Android)");
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("Accept", accept != null ? accept : "application/json");
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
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

    // ---------------- 更新提示与下载 ----------------

    private static void showUpdateDialog(Activity a, Info info) {
        String notes = info.notes == null || info.notes.isEmpty() ? "修复问题并优化体验。" : info.notes;
        String msg = notes + "\n\n当前版本 v" + currentVersionName(a) + "  →  v" + info.versionName
                + "\n下载失败时会自动切换备用线路。";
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

    private static List<String> buildCandidates(Info info) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (!info.apkUrl.isEmpty()) set.add(info.apkUrl);
        for (String m : info.apkMirrors) if (m != null && !m.trim().isEmpty()) set.add(m.trim());
        String fn = "qingying-" + info.versionName + ".apk";
        set.add("https://cdn.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/releases/" + fn);
        set.add("https://fastly.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/releases/" + fn);
        set.add("https://raw.githubusercontent.com/" + OWNER + "/" + REPO + "/main/releases/" + fn);
        return new ArrayList<>(set);
    }

    private static void download(Activity a, Info info) {
        List<String> cands = buildCandidates(info);
        if (startDownload(a.getApplicationContext(), cands, 0)) {
            Ui.snackbar(a, "已开始下载，完成后会提示安装（失败会自动切换线路）");
        } else {
            Ui.snackbar(a, "无法开始下载，正在用浏览器打开下载链接");
            openBrowser(a, cands);
        }
    }

    private static boolean startDownload(Context app, List<String> cands, int index) {
        if (cands == null || index < 0 || index >= cands.size()) return false;
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return false;
        try {
            String url = cands.get(index);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle("轻盈 新版本")
                    .setDescription("正在下载安装包…")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "qingying-update.apk");
            long id = dm.enqueue(req);
            Prefs.setPendingDownload(app, id, joinUrls(cands), index);
            registerInstallReceiver(app);
            Log.i(TAG, "download start idx=" + index + " url=" + url + " id=" + id);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "download start failed idx=" + index + ": " + brief(e));
            return startDownload(app, cands, index + 1);
        }
    }

    private static void openBrowser(Activity a, List<String> cands) {
        if (cands == null || cands.isEmpty()) {
            Ui.snackbar(a, "没有可用的下载地址，请稍后重试");
            return;
        }
        String url = cands.get(0);
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Ui.snackbar(a, "没有可用的浏览器，请手动访问：\n" + url);
        }
    }

    private static String joinUrls(List<String> urls) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < urls.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(urls.get(i));
        }
        return sb.toString();
    }

    private static List<String> splitUrls(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String u : s.split("\n")) {
            u = u.trim();
            if (!u.isEmpty()) out.add(u);
        }
        return out;
    }

    private static void registerInstallReceiver(final Context app) {
        if (installReceiver != null) return;
        installReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
                long doneId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                handleDownloadComplete(app, doneId);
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
            Log.w(TAG, "register receiver failed: " + brief(e));
        }
    }

    private static int queryStatus(DownloadManager dm, long id) {
        Cursor cur = null;
        try {
            cur = dm.query(new DownloadManager.Query().setFilterById(id));
            if (cur != null && cur.moveToFirst()) {
                return cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return -1;
    }

    /** 下载结束：成功则拉起安装；失败/被移除则自动切换下一条备用线路。 */
    private static void handleDownloadComplete(Context app, long doneId) {
        long pending = Prefs.pendingDownloadId(app);
        if (pending <= 0 || doneId != pending) return;
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) {
            Prefs.clearPendingDownload(app);
            return;
        }
        int status = queryStatus(dm, doneId);
        Log.i(TAG, "download complete id=" + doneId + " status=" + status);
        if (status == DownloadManager.STATUS_SUCCESSFUL) {
            promptInstall(app, doneId);
            return;
        }
        try {
            dm.remove(doneId);
        } catch (Exception ignored) {
        }
        List<String> cands = splitUrls(Prefs.pendingDownloadUrls(app));
        int idx = Prefs.pendingDownloadIndex(app);
        if (startDownload(app, cands, idx + 1)) {
            Log.i(TAG, "download failed, switched to mirror idx=" + (idx + 1));
            android.widget.Toast.makeText(app, "下载线路失败，已自动切换备用线路重试", android.widget.Toast.LENGTH_SHORT).show();
        } else {
            Prefs.clearPendingDownload(app);
            android.widget.Toast.makeText(app, "更新包下载失败，请稍后重试或前往 GitHub Releases 下载",
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** 处理未完成的下载：已完成→提示安装；失败→切换线路；进行中→继续等广播。 */
    private static void resumePending(Context app) {
        long pending = Prefs.pendingDownloadId(app);
        if (pending <= 0) return;
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) {
            Prefs.clearPendingDownload(app);
            return;
        }
        int status = queryStatus(dm, pending);
        if (status == DownloadManager.STATUS_SUCCESSFUL) {
            promptInstall(app, pending);
        } else if (status == DownloadManager.STATUS_RUNNING
                || status == DownloadManager.STATUS_PENDING
                || status == DownloadManager.STATUS_PAUSED) {
            registerInstallReceiver(app);
        } else {
            handleDownloadComplete(app, pending);
        }
    }

    /** 拉起系统安装器；若未开启“安装未知应用”先引导授权（保留待处理记录，返回应用后自动继续）。 */
    private static void promptInstall(Context app, long downloadId) {
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return;
        try {
            int status = queryStatus(dm, downloadId);
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                handleDownloadComplete(app, downloadId);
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
                android.widget.Toast.makeText(app, "请允许「轻盈」安装应用，返回后会自动继续安装",
                        android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(dm.getUriForDownloadedFile(downloadId), "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            app.startActivity(install);
            Prefs.clearPendingDownload(app);
        } catch (Exception e) {
            Log.w(TAG, "promptInstall failed: " + brief(e));
            // 保留待处理记录：用户仍可通过下载完成通知或“下载”目录手动安装
        }
    }
}
