package app.mrcool.extension.smartlauncher;

import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static app.mrcool.extension.smartlauncher.Launcher034.*;

/** The launcher's panel drawable is shared by Home, Search, the feed and the App page. */
public final class AppPageBackground {
    private static final WeakHashMap<Object, Boolean> drawers = new WeakHashMap<>();
    private static final ExecutorService renderer = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final RectF bounds = new RectF();
    private static WeakReference<Drawable> current = new WeakReference<>(null);
    private static SharedPreferences prefs;
    private static float progress;
    private static int dim = -1, blur = -1;
    private static Paint source;
    private static Bitmap background;
    private static int generation;
    private static boolean overlay;
    private static Context appContext;

    public static void panel(int id, View view, Object style) {
        if (id != 20) return;
        drawers.put(style, true);
        appContext = view.getContext().getApplicationContext();
        prefs = view.getContext().getSharedPreferences("mrcool_drawer", Context.MODE_PRIVATE);
        refresh();
    }

    public static void transition(Drawable drawable, Object from, Object to, float fraction) {
        if (current.get() != drawable) current = new WeakReference<>(drawable);
        progress = Transition.opacity(drawers.containsKey(from), drawers.containsKey(to), fraction);
    }

    static final class Transition {
        static float opacity(boolean fromDrawer, boolean toDrawer, float fraction) {
            // Match pi0.V. Smart Launcher finishes the panel fade halfway through a swipe.
            float t = Math.min(1f, Math.max(0f, fraction));
            float weight = (fromDrawer ? 1f - t : 0f) + (toDrawer ? t : 0f);
            return Math.min(1f, 2f * weight);
        }
    }

    private static void refresh() {
        boolean enabled = prefs.getBoolean("backgroundEnabled", true);
        dim = enabled && prefs.getBoolean("dimOverride", false) ? prefs.getInt("dim", 40) : -1;
        blur = enabled && prefs.getBoolean("blurOverride", false) ? prefs.getInt("blur", 25) : -1;
        generation++;
        background = null;
        source = null;
        Drawable drawable = current.get();
        if (drawable != null) drawable.invalidateSelf();
    }

    public static void draw(Canvas canvas, Paint stock, Drawable drawable, Object theme) {
        if (progress <= 0f || current.get() != drawable || (dim < 0 && blur < 0)) {
            canvas.drawPaint(stock);
            return;
        }
        // A theme or wallpaper refresh replaces the stock layer and its Paint.
        if (source != stock) {
            source = stock;
            background = null;
            int token = ++generation;
            int radius = blur;
            boolean keepTint = dim < 0;
            renderer.execute(() -> render(theme, drawable, radius, keepTint, token));
        }
        if (background == null || background.isRecycled()) {
            canvas.drawPaint(stock);
        } else {
            if (!overlay && stock.getAlpha() > Math.round(255 * progress)) canvas.drawPaint(stock);
            float w = background.getWidth(), h = background.getHeight();
            float scale = Math.max(canvas.getWidth() / w, canvas.getHeight() / h);
            float x = (canvas.getWidth() - w * scale) / 2f;
            float y = (canvas.getHeight() - h * scale) / 2f;
            bounds.set(x, y, x + w * scale, y + h * scale);
            paint.setAlpha(Math.round(255 * progress));
            canvas.drawBitmap(background, null, bounds, paint);
            // Flat and gradient themes store their tint in the stock shader.
            if (overlay) canvas.drawPaint(stock);
        }
        if (dim > 0) canvas.drawColor(Math.round(255f * dim / 100f * progress) << 24);
    }

    private static void render(Object theme, Drawable drawable, int radius, boolean keepTint, int token) {
        try {
            boolean blurOn = radius >= 0;
            Bitmap original = (Bitmap) field(theme, "n");
            if (original == null || original.isRecycled()) {
                original = wallpaper();
                Log.i("AppPageBackground", "Theme wallpaper missing; "
                        + (original != null ? "using system wallpaper" : "system wallpaper unavailable"));
            }
            if (original == null || original.isRecycled()) return;
            Object style = field(drawable, "d");
            boolean blurred = type("scc").isInstance(style);
            if (radius < 0) radius = blurred ? (int) get(style, "e") : 0;
            int vibrancy = blurred ? (int) get(style, "f") : 100;
            // hta.t returns a fresh, sized bitmap, including when the radius is zero.
            Bitmap layer = (Bitmap) await(theme, "t",
                    new Class<?>[]{Bitmap.class, int.class, int.class, type("zi2")},
                    original, radius, vibrancy, null);
            if (keepTint && blurred && layer != original) {
                call(type("hta"), "s", new Class<?>[]{Bitmap.class, int.class, int.class, type("lcc")},
                        layer, get(style, "b"), get(style, "c"), get(style, "d"));
            }
            // With Blur off, flat and gradient themes keep the stock shader over the layer.
            // With Blur on (including radius zero), the wallpaper layer replaces that theme background.
            boolean useOverlay = keepTint && !blurred && !blurOn;
            main.post(() -> {
                if (token != generation) return;
                overlay = useOverlay;
                background = layer;
                drawable.invalidateSelf();
            });
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w("AppPageBackground", "Using the original panel paint", failure);
        }
    }

    // Some devices do not expose the launcher's cached wallpaper bitmap to the theme.
    // Try the platform wallpaper before leaving the stock background in place.
    private static Bitmap wallpaper() {
        if (appContext == null) return null;
        try {
            Drawable wallpaper = WallpaperManager.getInstance(appContext).getDrawable();
            if (wallpaper == null) return null;
            if (wallpaper instanceof BitmapDrawable) {
                Bitmap bitmap = ((BitmapDrawable) wallpaper).getBitmap();
                if (bitmap != null && !bitmap.isRecycled()) return bitmap;
            }
            int width = wallpaper.getIntrinsicWidth();
            int height = wallpaper.getIntrinsicHeight();
            if (width <= 0 || height <= 0) return null;
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            wallpaper.setBounds(0, 0, width, height);
            wallpaper.draw(canvas);
            return bitmap;
        } catch (Throwable failure) {
            Log.w("AppPageBackground", "Cannot read system wallpaper", failure);
            return null;
        }
    }

    public static final class SettingsRow {}

    private static List<Object> insertSettingsRow(List<?> stock, Object row) {
        List<Object> rows = new ArrayList<>(stock);
        rows.add(1, row);
        return rows;
    }

    public static final class SettingsAction {
        private final Context context;

        public SettingsAction(Context context) {
            this.context = context;
        }

        public void open() {
            prefs = context.getSharedPreferences("mrcool_drawer", Context.MODE_PRIVATE);
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            int pad = Math.round(20 * context.getResources().getDisplayMetrics().density);
            content.setPadding(pad, pad, pad, 0);
            SharedPreferences.Editor changes = prefs.edit();
            Switch master = new Switch(context);
            master.setText("Use custom background");
            master.setChecked(prefs.getBoolean("backgroundEnabled", true));
            content.addView(master);
            LinearLayout controls = new LinearLayout(context);
            controls.setOrientation(LinearLayout.VERTICAL);
            content.addView(controls);
            controls.setVisibility(master.isChecked() ? View.VISIBLE : View.GONE);
            master.setOnCheckedChangeListener((button, enabled) -> {
                changes.putBoolean("backgroundEnabled", enabled);
                controls.setVisibility(enabled ? View.VISIBLE : View.GONE);
            });
            slider(controls, changes, "dim", "Dim", "%", 40);
            slider(controls, changes, "blur", "Blur radius", "", 25);
            ScrollView scroll = new ScrollView(context);
            scroll.addView(content);
            new AlertDialog.Builder(context).setTitle("App page background")
                    .setMessage("Turn off the custom background to use the launcher theme and keep your settings. Blur also needs Smart Launcher to read your wallpaper. If Blur does not change the background, allow Photos and media or All files access for Smart Launcher in Android settings.")
                    .setView(scroll).setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        changes.apply();
                        refresh();
                    }).show();
        }

        private void slider(LinearLayout parent, SharedPreferences.Editor changes, String key,
                            String label, String unit, int initial) {
            Switch toggle = new Switch(context);
            SeekBar bar = new SeekBar(context);
            toggle.setChecked(prefs.getBoolean(key + "Override", false));
            bar.setEnabled(toggle.isChecked());
            bar.setMax(100);
            bar.setProgress(prefs.getInt(key, initial));
            bar.setContentDescription(label);
            toggle.setText(label + "  " + bar.getProgress() + unit);
            toggle.setOnCheckedChangeListener((button, enabled) -> {
                changes.putBoolean(key + "Override", enabled);
                bar.setEnabled(enabled);
            });
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar view, int value, boolean user) {
                    toggle.setText(label + "  " + value + unit);
                    changes.putInt(key, value);
                }
                public void onStartTrackingTouch(SeekBar view) {}
                public void onStopTrackingTouch(SeekBar view) {}
            });
            parent.addView(toggle);
            parent.addView(bar);
        }
    }
}
