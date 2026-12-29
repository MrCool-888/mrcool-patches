package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Fragment;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;

import android.widget.Toast;

import java.io.IOException;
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
    private static int dim = -1, blur = -1, tint;
    private static Paint source;
    private static Bitmap background;
    private static int generation;
    private static boolean warned;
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
        tint = prefs.getInt("drawerTint", 0) & 0xffffff;
        dim = enabled && prefs.getBoolean("dimOverride", false) ? prefs.getInt("dim", 40) : -1;
        blur = enabled && prefs.getBoolean("blurOverride", false) ? prefs.getInt("blur", 25) : -1;
        warned = false;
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
            String image = prefs.getString("drawerImage", null);
            renderer.execute(() -> render(theme, drawable, radius, keepTint, token, image));
        }
        // Leave the live wallpaper visible under the scrim even if Android
        // denies bitmap access. An opaque stock panel would hide it completely.
        if (background != null && !background.isRecycled()) {
            if (stock.getAlpha() > Math.round(255 * progress)) canvas.drawPaint(stock);
            float w = background.getWidth(), h = background.getHeight();
            float scale = Math.max(canvas.getWidth() / w, canvas.getHeight() / h);
            float x = (canvas.getWidth() - w * scale) / 2f;
            float y = (canvas.getHeight() - h * scale) / 2f;
            bounds.set(x, y, x + w * scale, y + h * scale);
            paint.setAlpha(Math.round(255 * progress));
            canvas.drawBitmap(background, null, bounds, paint);
        }
        if (dim > 0) canvas.drawColor((Math.round(255f * dim / 100f * progress) << 24) | tint);
    }

    private static void render(Object theme, Drawable drawable, int radius, boolean keepTint, int token, String image) {
        try {
            Bitmap original = image == null ? (Bitmap) field(theme, "n") : readImage(Uri.parse(image));
            if (original == null || original.isRecycled()) {
                original = wallpaper();
                Log.i("AppPageBackground", "Theme wallpaper missing; "
                        + (original != null ? "using system wallpaper" : "system wallpaper unavailable"));
            }
            if (original == null || original.isRecycled()) {
                if (radius > 0) unavailable(token);
                return;
            }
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
            main.post(() -> {
                if (token != generation) return;
                background = layer;
                drawable.invalidateSelf();
            });
        } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
            Log.w("AppPageBackground", "Could not render the drawer image", failure);
            unavailable(token);
        }
    }

    private static void unavailable(int token) {
        main.post(() -> {
            if (token != generation || warned) return;
            warned = true;
            Toast.makeText(appContext, "Cannot read wallpaper. Choose an image in App page background to use Blur.",
                    Toast.LENGTH_LONG).show();
        });
    }

    private static Bitmap readImage(Uri uri) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(appContext.getContentResolver(), uri);
        return ImageDecoder.decodeBitmap(source, (decoder, info, input) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            float scale = Math.min(1f, 2560f / Math.max(w, h));
            decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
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
        } catch (RuntimeException failure) {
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

    public static final class ImagePicker extends Fragment {
        private SettingsAction owner;

        @Override public void onActivityResult(int request, int result, Intent data) {
            if (result == Activity.RESULT_OK && data != null && data.getData() != null && owner != null) {
                owner.image = data.getData();
                owner.updateImageButton();
            }
            getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss();
        }
    }

    public static final class SettingsAction {
        private final Context context;
        private Uri image;
        private Button choose;

        private void updateImageButton() {
            choose.setText(image == null ? "Choose wallpaper image" : "Use system wallpaper");
        }

        private void chooseImage() {
            if (image != null) {
                image = null;
                updateImageButton();
                return;
            }
            Context host = context;
            while (host instanceof ContextWrapper && !(host instanceof Activity)) {
                host = ((ContextWrapper) host).getBaseContext();
            }
            if (!(host instanceof Activity)) return;
            ImagePicker picker = new ImagePicker();
            picker.owner = this;
            ((Activity) host).getFragmentManager().beginTransaction().add(picker, "drawerImage").commitNow();
            try {
                picker.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1);
            } catch (android.content.ActivityNotFoundException unavailable) {
                picker.getFragmentManager().beginTransaction().remove(picker).commit();
                Toast.makeText(context, "No image picker available.", Toast.LENGTH_SHORT).show();
            }
        }

        private void save(SharedPreferences.Editor changes) {
            String previous = prefs.getString("drawerImage", null);
            String next = image == null ? null : image.toString();
            if (!java.util.Objects.equals(previous, next)) {
                try {
                    if (image != null) context.getContentResolver().takePersistableUriPermission(
                            image, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    changes.putString("drawerImage", next);
                } catch (SecurityException denied) {
                    Toast.makeText(context, "Cannot keep access to this image. Choose a local file.", Toast.LENGTH_LONG).show();
                    return;
                }
                if (previous != null) {
                    try {
                        context.getContentResolver().releasePersistableUriPermission(
                                Uri.parse(previous), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (SecurityException ignored) { /* The provider already revoked access. */ }
                }
            }
            changes.apply();
            refresh();
        }

        public SettingsAction(Context context) {
            this.context = context;
        }

        public void open() {
            prefs = context.getSharedPreferences("mrcool_drawer", Context.MODE_PRIVATE);
            appContext = context.getApplicationContext();
            String saved = prefs.getString("drawerImage", null);
            image = saved == null ? null : Uri.parse(saved);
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
            Switch dimToggle = slider(controls, changes, "dim", "Dim", "%", 40);
            Button color = new Button(context);
            String[] names = {"Black", "Navy", "Plum", "Forest", "White"};
            int[] colors = {0, 0x10264c, 0x421d45, 0x103a30, 0xffffff};
            int savedTint = prefs.getInt("drawerTint", 0);
            int selected = 0;
            for (int i = 0; i < colors.length; i++) if (colors[i] == savedTint) selected = i;
            color.setText("Dim tint · " + names[selected]);
            color.setOnClickListener(v -> new AlertDialog.Builder(context).setTitle("Dim tint")
                    .setItems(names, (dialog, which) -> {
                        changes.putInt("drawerTint", colors[which]);
                        color.setText("Dim tint · " + names[which]);
                        dimToggle.setChecked(true);
                    }).show());
            controls.addView(color);
            slider(controls, changes, "blur", "Blur radius", "", 25);
            choose = new Button(context);
            updateImageButton();
            choose.setOnClickListener(v -> chooseImage());
            controls.addView(choose);
            ScrollView scroll = new ScrollView(context);
            scroll.addView(content);
            new AlertDialog.Builder(context).setTitle("App page background")
                    .setMessage("Enable Dim or Blur below. If Android blocks wallpaper access, choose the same image here for Blur. Home stays unchanged.")
                    .setView(scroll).setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> save(changes)).show();
        }

        private Switch slider(LinearLayout parent, SharedPreferences.Editor changes, String key,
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
            return toggle;
        }
    }
}
