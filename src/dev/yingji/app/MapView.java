package dev.yingji.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 轻量瓦片地图控件：平移、双指缩放、瓦片磁盘/内存缓存、路线折线、标记与模拟位置。
 * 数据模型统一使用 WGS-84；当底图为高德（GCJ-02）时仅在绘图层做坐标转换。
 */
public class MapView extends View {

    public static class Pin {
        public double lat, lng;
        public int color;
        public String label;
        public boolean selected;
        public Object tag;

        public Pin(double lat, double lng, int color, String label, boolean selected, Object tag) {
            this.lat = lat;
            this.lng = lng;
            this.color = color;
            this.label = label;
            this.selected = selected;
            this.tag = tag;
        }
    }

    public interface OnMapListener {
        default void onMapTap(double lat, double lng) {}
        default void onPinTap(int index) {}
    }

    private static final int TILE = 256;
    private static final int MIN_Z = 3;
    private static final int MAX_Z = 19; // OSM 瓦片最高级别；高德栅格最高为 18
    private static final int MAX_MEM_TILES = 48;

    private final LruCache<String, Bitmap> memCache = new LruCache<String, Bitmap>(MAX_MEM_TILES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return 1;
        }
    };
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Set<String> loading = Collections.synchronizedSet(new HashSet<>());
    private final ConcurrentHashMap<String, Long> failedAt = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();

    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint attrBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint attrText = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;
    private final int touchSlop;
    private final float minSize;

    private String source = "amap";
    private double centerLat = 39.90872;
    private double centerLng = 116.39745;
    private float zoom = 15f;

    private final List<Pin> pins = new ArrayList<>();
    private List<double[]> path = null;
    private float pathProgress = -1f;
    private boolean hasSim = false;
    private double simLat, simLng;
    private boolean hasReal = false;
    private double realLat, realLng;
    private OnMapListener listener;

    private float downX, downY, lastX, lastY;
    private long downTime;
    private boolean dragging;
    private final ScaleGestureDetector scaleDetector;

    public MapView(Context c) {
        this(c, null);
    }

    public MapView(Context c, AttributeSet attrs) {
        super(c, attrs);
        density = c.getResources().getDisplayMetrics().density;
        touchSlop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        minSize = 0f;
        shadowPaint.setColor(0x33000000);
        pinStroke.setColor(Color.WHITE);
        pinStroke.setStyle(Paint.Style.STROKE);
        pinStroke.setStrokeWidth(dp(2f));
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        attrBg.setColor(0xE61A1C1F);
        attrText.setColor(0xFFFFFFFF);
        attrText.setTextSize(sp(10f));
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                // 打薄双指缩放系数，避免轻轻一捏就跨过好几级
                float factor = (float) Math.pow(d.getScaleFactor(), 0.52f);
                zoomAround(zoom * factor, d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        scaleDetector.setQuickScaleEnabled(false);
        setBackgroundColor(0xFF1B1D20);
    }

    private float dp(float v) {
        return v * density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }

    // ---------------- 对外接口 ----------------

    public void setSource(String src) {
        if (src == null) src = "amap";
        if (src.equals(source)) return;
        source = src;
        failedAt.clear();
        invalidate();
    }

    public String getSource() {
        return source;
    }

    public void setCenter(double lat, double lng) {
        centerLat = lat;
        centerLng = lng;
        invalidate();
    }

    public void setView(double lat, double lng, float zoomValue) {
        centerLat = lat;
        centerLng = lng;
        zoom = clampZoom(zoomValue);
        invalidate();
    }

    public void animateTo(double lat, double lng, float toZoom) {
        final double lat0 = centerLat, lng0 = centerLng;
        final float z0 = zoom, z1 = clampZoom(toZoom);
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(300);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(an -> {
            float t = (float) an.getAnimatedValue();
            centerLat = lat0 + (lat - lat0) * t;
            centerLng = lng0 + (lng - lng0) * t;
            zoom = z0 + (z1 - z0) * t;
            invalidate();
        });
        a.start();
    }

    public double centerLat() {
        return centerLat;
    }

    public double centerLng() {
        return centerLng;
    }

    public float zoom() {
        return zoom;
    }

    public void setPins(List<Pin> list) {
        pins.clear();
        if (list != null) pins.addAll(list);
        invalidate();
    }

    public List<Pin> pins() {
        return pins;
    }

    /** 折线顶点（WGS-84）。传 null 清除。 */
    public void setPath(List<Place> points) {
        if (points == null || points.isEmpty()) {
            path = null;
        } else {
            path = new ArrayList<>();
            for (Place p : points) path.add(new double[]{p.lat, p.lng});
        }
        invalidate();
    }

    /** 0..1 表示已走过的比例；<0 表示不显示进度。 */
    public void setPathProgress(float progress) {
        pathProgress = progress;
        invalidate();
    }

    public void setSimPosition(double lat, double lng) {
        hasSim = true;
        simLat = lat;
        simLng = lng;
        invalidate();
    }

    public void clearSimPosition() {
        hasSim = false;
        invalidate();
    }

    /** 真实位置蓝点（仅本机显示）。 */
    public void setRealPosition(double lat, double lng) {
        hasReal = true;
        realLat = lat;
        realLng = lng;
        invalidate();
    }

    public void clearRealPosition() {
        hasReal = false;
        invalidate();
    }

    public void setListener(OnMapListener l) {
        listener = l;
    }

    // ---------------- 投影 ----------------

    /** 各底图可用的最高瓦片级别：高德栅格到 18，OSM 到 19。 */
    private int maxTileZ() {
        return "amap".equals(source) ? 18 : MAX_Z;
    }

    /** 允许放大到 20 级：超过瓦片级别后由最高级瓦片放大显示，获得更近的街区视角。 */
    private int maxZoom() {
        return 20;
    }

    private float clampZoom(float z) {
        return Math.max(MIN_Z, Math.min(maxZoom(), z));
    }

    private int zInt() {
        // 以可用瓦片级别为准，缩放倍数由 scale() 承担，避免请求不存在的 19/20 级瓦片
        return Math.max(MIN_Z, Math.min(maxTileZ(), (int) Math.floor(zoom)));
    }

    private double scale() {
        return Math.pow(2.0, zoom - zInt());
    }

    private static double worldSize(int z) {
        return TILE * (double) (1 << z);
    }

    private double[] toMap(double lat, double lng) {
        if ("amap".equals(source)) return Geo.wgsToGcj(lat, lng);
        return new double[]{lat, lng};
    }

    private double[] fromMap(double mLat, double mLng) {
        if ("amap".equals(source)) return Geo.gcjToWgs(mLat, mLng);
        return new double[]{mLat, mLng};
    }

    private static double wx(double lngM, int z) {
        return (lngM + 180.0) / 360.0 * worldSize(z);
    }

    private static double wy(double latM, double world) {
        double s = Math.sin(Math.toRadians(latM));
        s = Math.max(-0.999999, Math.min(0.999999, s));
        return (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * world;
    }

    private static double invLng(double x, double world) {
        return x / world * 360.0 - 180.0;
    }

    private static double invLat(double y, double world) {
        double t = y / world;
        double n = Math.PI * (1.0 - 2.0 * t);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    private double[] centerWorld(int z) {
        double[] m = toMap(centerLat, centerLng);
        return new double[]{wx(m[1], z), wy(m[0], worldSize(z))};
    }

    private float[] screenOfMap(double mLat, double mLng) {
        int z = zInt();
        double sc = scale();
        double world = worldSize(z);
        double[] cw = centerWorld(z);
        float sx = (float) ((wx(mLng, z) - cw[0]) * sc + getWidth() / 2.0);
        float sy = (float) ((wy(mLat, world) - cw[1]) * sc + getHeight() / 2.0);
        return new float[]{sx, sy};
    }

    private float[] screenOf(double lat, double lng) {
        double[] m = toMap(lat, lng);
        return screenOfMap(m[0], m[1]);
    }

    /** 屏幕坐标 → WGS-84。 */
    public double[] screenToWgs(float sx, float sy) {
        int z = zInt();
        double sc = scale();
        double world = worldSize(z);
        double[] cw = centerWorld(z);
        double x = cw[0] + (sx - getWidth() / 2.0) / sc;
        double y = cw[1] + (sy - getHeight() / 2.0) / sc;
        return fromMap(invLat(y, world), invLng(x, world));
    }

    // ---------------- 瓦片 ----------------

    private String tileKey(int z, int x, int y) {
        return source + "/" + z + "/" + x + "/" + y;
    }

    private String tileUrl(int z, int x, int y) {
        int n = 1 << z;
        int tx = ((x % n) + n) % n;
        if ("osm".equals(source)) {
            return "https://tile.openstreetmap.org/" + z + "/" + tx + "/" + y + ".png";
        }
        int sub = 1 + ((tx + y) & 3);
        return "https://webrd0" + sub + ".is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x="
                + tx + "&y=" + y + "&z=" + z;
    }

    private File tileFile(int z, int x, int y) {
        File dir = new File(getContext().getCacheDir(), "tiles/" + source);
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, z + "_" + x + "_" + y + ".png");
    }

    private Bitmap getTile(int z, int x, int y) {
        int n = 1 << z;
        int tx = ((x % n) + n) % n;
        if (y < 0 || y >= n) return null;
        String key = tileKey(z, tx, y);
        Bitmap mem = memCache.get(key);
        if (mem != null) return mem;
        File f = tileFile(z, tx, y);
        if (f.exists() && f.length() > 64) {
            Bitmap d = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (d != null) {
                memCache.put(key, d);
                return d;
            }
            f.delete();
        }
        Long fa = failedAt.get(key);
        long now = android.os.SystemClock.elapsedRealtime();
        if (fa != null && now - fa < 10000) return null;
        if (loading.add(key)) {
            pool.execute(() -> {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(tileUrl(z, tx, y)).openConnection();
                    try {
                        conn.setConnectTimeout(7000);
                        conn.setReadTimeout(9000);
                        conn.setRequestProperty("User-Agent", "QingyingMockLocation/1.0 (Android; map tiles)");
                        int code = conn.getResponseCode();
                        if (code != 200) throw new IOException("HTTP " + code);
                        byte[] data;
                        try (InputStream in = conn.getInputStream()) {
                            ByteArrayOutputStream bos = new ByteArrayOutputStream();
                            byte[] buf = new byte[8192];
                            int r;
                            while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
                            data = bos.toByteArray();
                        }
                        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bmp == null) throw new IOException("decode failed");
                        memCache.put(key, bmp);
                        failedAt.remove(key);
                        synchronized (fileLock) {
                            File tmp = new File(f.getAbsolutePath() + ".tmp");
                            try (FileOutputStream out = new FileOutputStream(tmp)) {
                                out.write(data);
                            }
                            if (!tmp.renameTo(f)) tmp.delete();
                        }
                    } finally {
                        conn.disconnect();
                    }
                } catch (Exception e) {
                    failedAt.put(key, android.os.SystemClock.elapsedRealtime());
                } finally {
                    loading.remove(key);
                    postInvalidate();
                }
            });
        }
        return null;
    }

    /** 仅从内存/磁盘缓存取瓦片（不发起网络请求），用于高倍缩放时的父级瓦片兜底。 */
    private Bitmap cachedTile(int z, int x, int y) {
        int n = 1 << z;
        int tx = ((x % n) + n) % n;
        if (y < 0 || y >= n) return null;
        String key = tileKey(z, tx, y);
        Bitmap mem = memCache.get(key);
        if (mem != null) return mem;
        File f = tileFile(z, tx, y);
        if (f.exists() && f.length() > 64) {
            Bitmap d = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (d != null) {
                memCache.put(key, d);
                return d;
            }
        }
        return null;
    }

    // ---------------- 绘制 ----------------

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        canvas.drawColor(0xFF1B1D20);
        int z = zInt();
        double sc = scale();
        double world = worldSize(z);
        int n = 1 << z;
        double[] cw = centerWorld(z);
        double left = cw[0] - (w / 2.0) / sc;
        double right = cw[0] + (w / 2.0) / sc;
        double top = cw[1] - (h / 2.0) / sc;
        double bottom = cw[1] + (h / 2.0) / sc;
        int tx0 = (int) Math.floor(left / TILE);
        int tx1 = (int) Math.floor(right / TILE);
        int ty0 = (int) Math.max(0, Math.floor(top / TILE));
        int ty1 = (int) Math.min(n - 1, Math.floor(bottom / TILE));
        Rect src = new Rect(0, 0, TILE, TILE);
        RectF dst = new RectF();
        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                Bitmap bmp = getTile(z, tx, ty);
                float sx = (float) ((tx * (double) TILE - cw[0]) * sc + w / 2.0);
                float sy = (float) ((ty * (double) TILE - cw[1]) * sc + h / 2.0);
                float size = (float) (TILE * sc) + 1f;
                if (bmp != null) {
                    dst.set(sx, sy, sx + size, sy + size);
                    canvas.drawBitmap(bmp, src, dst, tilePaint);
                } else {
                    // 当前级别瓦片缺失/未加载时，用已缓存的上级瓦片对应象限放大补位，避免空白
                    Bitmap parent = null;
                    Rect psrc = new Rect();
                    for (int k = 1; k <= 3 && parent == null; k++) {
                        int pz = z - k;
                        if (pz < MIN_Z) break;
                        int ptx = tx >> k, pty = ty >> k;
                        if (pty < 0 || pty >= (1 << pz)) break;
                        Bitmap pb = cachedTile(pz, ptx, pty);
                        if (pb != null) {
                            int sub = TILE >> k;
                            int cx = tx - (ptx << k), cy = ty - (pty << k);
                            psrc.set(cx * sub, cy * sub, cx * sub + sub, cy * sub + sub);
                            parent = pb;
                        }
                    }
                    if (parent != null) {
                        dst.set(sx, sy, sx + size, sy + size);
                        canvas.drawBitmap(parent, psrc, dst, tilePaint);
                    }
                }
            }
        }

        drawRoute(canvas);
        drawPins(canvas);
        if (hasReal) drawRealDot(canvas, realLat, realLng);
        if (hasSim) drawBlueDot(canvas, simLat, simLng);
        drawAttribution(canvas, w, h);
    }

    private void drawRoute(Canvas canvas) {
        if (path == null || path.size() < 2) return;
        List<float[]> pts = new ArrayList<>(path.size());
        for (double[] p : path) pts.add(screenOf(p[0], p[1]));
        // 白色描边 + 主色
        Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeCap(Paint.Cap.ROUND);
        outline.setStrokeJoin(Paint.Join.ROUND);
        outline.setColor(0xFFFFFFFF);
        outline.setStrokeWidth(dp(9f));
        Paint main = new Paint(Paint.ANTI_ALIAS_FLAG);
        main.setStyle(Paint.Style.STROKE);
        main.setStrokeCap(Paint.Cap.ROUND);
        main.setStrokeJoin(Paint.Join.ROUND);
        main.setColor(MAP_BLUE);
        main.setStrokeWidth(dp(5f));

        Path p = new Path();
        p.moveTo(pts.get(0)[0], pts.get(0)[1]);
        for (int i = 1; i < pts.size(); i++) p.lineTo(pts.get(i)[0], pts.get(i)[1]);
        canvas.drawPath(p, outline);
        canvas.drawPath(p, main);

        if (pathProgress >= 0f && pathProgress <= 1f) {
            float target = Math.min(1f, pathProgress);
            Path done = new Path();
            done.moveTo(pts.get(0)[0], pts.get(0)[1]);
            double total = 0;
            int count = path.size();
            double[] cum = new double[count];
            for (int i = 1; i < count; i++) {
                total += Geo.distance(path.get(i - 1)[0], path.get(i - 1)[1], path.get(i)[0], path.get(i)[1]);
                cum[i] = total;
            }
            double goal = total * target;
            float lastX = pts.get(0)[0], lastY = pts.get(0)[1];
            for (int i = 1; i < count; i++) {
                if (cum[i] <= goal) {
                    done.lineTo(pts.get(i)[0], pts.get(i)[1]);
                    lastX = pts.get(i)[0];
                    lastY = pts.get(i)[1];
                } else {
                    double segLen = cum[i] - cum[i - 1];
                    double f = segLen <= 0 ? 0 : (goal - cum[i - 1]) / segLen;
                    float x = (float) (pts.get(i - 1)[0] + (pts.get(i)[0] - pts.get(i - 1)[0]) * f);
                    float y = (float) (pts.get(i - 1)[1] + (pts.get(i)[1] - pts.get(i - 1)[1]) * f);
                    done.lineTo(x, y);
                    lastX = x;
                    lastY = y;
                    break;
                }
            }
            Paint donePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            donePaint.setStyle(Paint.Style.STROKE);
            donePaint.setStrokeCap(Paint.Cap.ROUND);
            donePaint.setStrokeJoin(Paint.Join.ROUND);
            donePaint.setColor(MAP_GREEN);
            donePaint.setStrokeWidth(dp(5f));
            canvas.drawPath(done, donePaint);
            // 已走过终点的小圆点
            Paint endPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            endPaint.setColor(MAP_GREEN);
            canvas.drawCircle(lastX, lastY, dp(5f), endPaint);
        }
    }

    private void drawPins(Canvas canvas) {
        for (Pin pin : pins) {
            float[] p = screenOf(pin.lat, pin.lng);
            if (p[0] < -dp(40) || p[0] > getWidth() + dp(40) || p[1] < -dp(10) || p[1] > getHeight() + dp(50)) {
                continue;
            }
            drawPin(canvas, p[0], p[1], pin.color, pin.label, pin.selected);
        }
    }

    private void drawPin(Canvas canvas, float x, float y, int color, String label, boolean selected) {
        float s = selected ? 1.16f : 1f;
        float r = dp(12f) * s;
        float cy = y - dp(30f) * s;
        // 地面阴影
        canvas.drawOval(x - dp(7f) * s, y - dp(2.5f), x + dp(7f) * s, y + dp(3f), shadowPaint);
        Path p = new Path();
        p.moveTo(x, y);
        p.lineTo(x - r * 0.78f, cy + r * 0.66f);
        p.arcTo(new RectF(x - r, cy - r, x + r, cy + r), 135f, 270f);
        p.close();
        pinPaint.setColor(color);
        pinPaint.setStyle(Paint.Style.FILL);
        canvas.drawPath(p, pinPaint);
        canvas.drawPath(p, pinStroke);
        // 中心白点
        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        inner.setColor(Color.WHITE);
        if (label != null && !label.isEmpty()) {
            textPaint.setTextSize(sp(11f));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(label, x, cy - (fm.ascent + fm.descent) / 2f, textPaint);
        } else {
            canvas.drawCircle(x, cy, dp(4.4f) * s, inner);
        }
    }

    private static final int MAP_BLUE = 0xFF1A73E8;
    private static final int MAP_GREEN = 0xFF34A853;

    /** 真实位置：蓝色圆点 + 半透明光晕（与模拟位置的实心定位点区分）。 */
    private void drawRealDot(Canvas canvas, double lat, double lng) {
        float[] p = screenOf(lat, lng);
        if (p[0] < -dp(40) || p[0] > getWidth() + dp(40) || p[1] < -dp(40) || p[1] > getHeight() + dp(40)) return;
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0x261A73E8);
        canvas.drawCircle(p[0], p[1], dp(20f), dotPaint);
        dotPaint.setColor(MAP_BLUE);
        canvas.drawCircle(p[0], p[1], dp(8f), dotPaint);
        dotPaint.setColor(Color.WHITE);
        dotPaint.setStyle(Paint.Style.STROKE);
        dotPaint.setStrokeWidth(dp(2.5f));
        canvas.drawCircle(p[0], p[1], dp(8f), dotPaint);
    }

    private void drawBlueDot(Canvas canvas, double lat, double lng) {
        float[] p = screenOf(lat, lng);
        if (p[0] < -dp(40) || p[0] > getWidth() + dp(40) || p[1] < -dp(40) || p[1] > getHeight() + dp(40)) return;
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0x331A73E8);
        canvas.drawCircle(p[0], p[1], dp(24f), dotPaint);
        dotPaint.setColor(0x4D1A73E8);
        canvas.drawCircle(p[0], p[1], dp(15f), dotPaint);
        dotPaint.setColor(MAP_BLUE);
        canvas.drawCircle(p[0], p[1], dp(9f), dotPaint);
        dotPaint.setColor(Color.WHITE);
        canvas.drawCircle(p[0], p[1], dp(5f), dotPaint);
    }

    private void drawAttribution(Canvas canvas, int w, int h) {
        String attr = "amap".equals(source) ? "© 高德地图" : "© OpenStreetMap";
        float tw = attrText.measureText(attr);
        float padH = dp(5f);
        float baseY = h - dp(10f);
        RectF r = new RectF(dp(8f), baseY - dp(15f), dp(8f) + tw + padH * 2, baseY + dp(4f));
        canvas.drawRoundRect(r, dp(4f), dp(4f), attrBg);
        canvas.drawText(attr, r.left + padH, baseY - dp(1f), attrText);
    }

    // ---------------- 手势 ----------------

    private void panBy(float dxContent, float dyContent) {
        int z = zInt();
        double sc = scale();
        double world = worldSize(z);
        double[] cw = centerWorld(z);
        double nx = cw[0] - dxContent / sc;
        double ny = cw[1] - dyContent / sc;
        double[] wgs = fromMap(invLat(ny, world), invLng(nx, world));
        centerLat = wgs[0];
        centerLng = wgs[1];
        invalidate();
    }

    private void zoomAround(float newZoom, float fx, float fy) {
        float nz = clampZoom(newZoom);
        if (Math.abs(nz - zoom) < 0.0005f) return;
        double[] focal = screenToWgs(fx, fy);
        zoom = nz;
        float[] p = screenOf(focal[0], focal[1]);
        panBy(fx - p[0], fy - p[1]);
        invalidate();
    }

    private void handleTap(float x, float y) {
        for (int i = pins.size() - 1; i >= 0; i--) {
            Pin pin = pins.get(i);
            float[] p = screenOf(pin.lat, pin.lng);
            float cy = p[1] - dp(26f);
            if (Math.hypot(x - p[0], y - cy) <= dp(24f)) {
                if (listener != null) listener.onPinTap(i);
                return;
            }
        }
        double[] wgs = screenToWgs(x, y);
        if (listener != null) listener.onMapTap(wgs[0], wgs[1]);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scaleDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                downTime = android.os.SystemClock.uptimeMillis();
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() == 1 && !scaleDetector.isInProgress()) {
                    float x = e.getX(), y = e.getY();
                    float dx = x - lastX, dy = y - lastY;
                    lastX = x;
                    lastY = y;
                    if (!dragging && Math.hypot(x - downX, y - downY) > touchSlop) dragging = true;
                    if (dragging) panBy(dx, dy);
                } else {
                    dragging = true;
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                int idx = e.getActionIndex();
                int other = idx == 0 ? 1 : 0;
                if (other < e.getPointerCount()) {
                    lastX = e.getX(other);
                    lastY = e.getY(other);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (!dragging && android.os.SystemClock.uptimeMillis() - downTime < 350) {
                    handleTap(e.getX(), e.getY());
                }
                dragging = false;
                break;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return true;
    }

    /** 供界面格式化调试用。 */
    public String describeCenter() {
        return String.format(Locale.US, "%.5f,%.5f z%.1f %s", centerLat, centerLng, zoom, source);
    }

    public void shutdown() {
        pool.shutdownNow();
    }
}
