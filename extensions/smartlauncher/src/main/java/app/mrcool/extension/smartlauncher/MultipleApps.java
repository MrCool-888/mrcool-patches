package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Fragment;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.mrcool.extension.smartlauncher.DrawerRepository.App;

import static app.mrcool.extension.smartlauncher.DrawerRepository.checkUnlocked;

public final class MultipleApps {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final WeakHashMap<View, Integer> icons = new WeakHashMap<>();
    private static WeakReference<MultipleApps> current = new WeakReference<>(null);
    private final LinkedHashSet<Integer> selected = new LinkedHashSet<>();
    private final Activity activity;
    private final View drawer;
    private final Object home;
    private final LinearLayout bar;
    private final TextView count;
    private DrawerRepository repository;

    private MultipleApps(Activity activity, View drawer, Object home) {
        this.activity = activity;
        this.drawer = drawer;
        this.home = home;
        bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xff20252b);
        bar.setClickable(true);
        Button cancel = new Button(activity);
        cancel.setText("×");
        cancel.setTextSize(22);
        cancel.setContentDescription(activity.getString(android.R.string.cancel));
        cancel.setMinWidth(0);
        cancel.setMinimumWidth(0);
        cancel.setTextColor(0xffffffff);
        cancel.setOnClickListener(v -> finish());
        bar.addView(cancel, Math.round(48 * activity.getResources().getDisplayMetrics().density), -2);
        count = new TextView(activity);
        count.setGravity(Gravity.CENTER);
        count.setTextColor(0xffffffff);
        bar.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        Button add = new Button(activity);
        add.setText("Add to Home");
        add.setAllCaps(false);
        add.setTextColor(0xffffffff);
        add.setOnClickListener(v -> showActions(true));
        bar.addView(add);
        Button actions = new Button(activity);
        actions.setText("Actions");
        actions.setAllCaps(false);
        actions.setTextColor(0xffffffff);
        actions.setOnClickListener(v -> showActions(false));
        bar.addView(actions);
    }

    private static final String ENABLED = "multipleAppsEnabled";

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("mrcool_drawer", Context.MODE_PRIVATE);
    }

    public static boolean enabled(Context context) {
        return preferences(context).getBoolean(ENABLED, true);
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
            Switch toggle = new Switch(context);
            toggle.setText("Show Select multiple in the app menu");
            toggle.setChecked(enabled(context));
            int pad = Math.round(20 * context.getResources().getDisplayMetrics().density);
            toggle.setPadding(pad, pad, pad, pad);
            new AlertDialog.Builder(context).setTitle("Select multiple apps")
                    .setMessage("Long-press an app and choose Select multiple. Tap more apps in the drawer or a folder, then tap Actions.")
                    .setView(toggle).setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) ->
                            preferences(context).edit().putBoolean(ENABLED, toggle.isChecked()).apply())
                    .show();
        }
    }

    private interface Operation {
        void run() throws ReflectiveOperationException;
    }

    private void execute(Operation operation, Runnable done) {
        worker.execute(() -> {
            try {
                checkUnlocked(activity);
                operation.run();
                ui(done);
            } catch (IllegalStateException failure) {
                ui(() -> message(failure.getMessage()));
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w("MultipleApps", "Launcher action failed", failure);
                ui(() -> message("Could not finish. Check your apps before retrying."));
            }
        });
    }

    private void ui(Runnable action) {
        activity.runOnUiThread(() -> {
            if (!activity.isDestroyed() && !activity.isFinishing()) action.run();
        });
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }

    public static void bind(View icon, int id) {
        icons.put(icon, id);
        mark(icon, id);
    }

    private static final class Ring extends GradientDrawable {}

    private static void mark(View icon, int id) {
        MultipleApps session = current.get();
        boolean checked = session != null && session.selected.contains(id);
        if (checked && icon.getForeground() == null) {
            float dp = icon.getResources().getDisplayMetrics().density;
            Ring ring = new Ring();
            ring.setCornerRadius(12 * dp);
            ring.setColor(0x4049aaff);
            ring.setStroke(Math.round(2 * dp), 0xff65baff);
            icon.setForeground(ring);
            icon.setStateDescription("Selected");
        } else if (!checked && icon.getForeground() instanceof Ring) {
            icon.setForeground(null);
            icon.setStateDescription(null);
        }
    }

    // The patch implements the launcher's menu callback and dismisses the popup
    // before open(). Only create the selection bar when the user chooses the item.
    public static final class MenuAction {
        public final Object popup;
        private final Activity activity;
        private final Object home;
        private final int id;

        public MenuAction(Activity activity, Object popup, Object home, int id) {
            this.activity = activity;
            this.popup = popup;
            this.home = home;
            this.id = id;
        }

        public void open() {
            View drawer = activity.findViewById(0x7f0a0108); // build 034 R.id.drawer
            if (drawer == null || !drawer.isShown() || !enabled(activity)) return;
            try {
                checkUnlocked(activity);
            } catch (IllegalStateException locked) {
                Toast.makeText(activity, locked.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
            MultipleApps session = current.get();
            if (session == null || session.drawer != drawer) {
                session = new MultipleApps(activity, drawer, home);
                FrameLayout content = activity.findViewById(android.R.id.content);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -2);
                params.topMargin = drawer.getRootWindowInsets().getSystemWindowInsetTop();
                content.addView(session.bar, params);
                current = new WeakReference<>(session);
            }
            session.selected.add(id);
            session.update();
        }
    }

    public static boolean tap(View drawer, int id) {
        MultipleApps session = current.get();
        if (session == null || session.drawer != drawer) return false;
        if (!session.selected.add(id)) session.selected.remove(id);
        if (session.selected.isEmpty()) session.finish();
        else session.update();
        return true;
    }

    public static void progress(View drawer, float fraction) {
        MultipleApps session = current.get();
        if (fraction <= 0 && session != null && session.drawer == drawer) session.finish();
    }

    private void update() {
        count.setText(selected.size() + " selected");
        icons.forEach(MultipleApps::mark);
    }

    private void finish() {
        if (current.get() != this) return;
        current.clear();
        ((ViewGroup) bar.getParent()).removeView(bar);
        icons.forEach(MultipleApps::mark);
    }

    private void showActions(boolean addToHome) {
        LinkedHashSet<Integer> ids = new LinkedHashSet<>(selected);
        execute(() -> repository = new DrawerRepository(home), () -> {
            if (current.get() != this || !selected.equals(ids)) return;
            List<App> apps = new ArrayList<>();
            for (App app : repository.apps) if (ids.contains(app.id)) apps.add(app);
            if (apps.size() != ids.size()) message("The app list changed. Select the apps again.");
            else if (addToHome) addToHome(apps);
            else actions(apps);
        });
    }

    private void addToHome(List<App> apps) {
        try {
            List<Object> slots = DrawerRepository.placements(activity, apps.size());
            apply(() -> repository.addToHome(activity, apps, slots), "Added to Home");
        } catch (IllegalStateException full) {
            message(full.getMessage());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w("MultipleApps", "Home grid unavailable", failure);
            message("Could not read the active Home page.");
        }
    }

    private void actions(List<App> apps) {
        String[] choices = {"Add to Home", "Move to folder", "New folder", "Move to category", "Hide", "Uninstall"};
        new AlertDialog.Builder(activity).setTitle(apps.size() + " selected").setItems(choices, (dialog, which) -> {
            switch (which) {
                case 0:
                    addToHome(apps);
                    break;
                case 1:
                    List<App> folders = repository.folders;
                    if (folders.isEmpty()) {
                        message("Create a folder first.");
                        return;
                    }
                    String[] names = new String[folders.size()];
                    for (int i = 0; i < names.length; i++) names[i] = folders.get(i).label;
                    new AlertDialog.Builder(activity).setTitle("Move to folder").setItems(names, (d, index) ->
                            apply(() -> repository.move(apps, folders.get(index).id), "Moved to folder")).show();
                    break;
                case 2:
                    EditText input = new EditText(activity);
                    input.setSingleLine();
                    input.setHint("Folder name");
                    new AlertDialog.Builder(activity).setTitle("New folder").setView(input)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton("Create", (d, i) -> {
                                String name = input.getText().toString().trim();
                                if (name.isEmpty()) message("Enter a folder name.");
                                else apply(() -> repository.newFolder(apps, name), "Folder created");
                            }).show();
                    break;
                case 3:
                    List<String[]> targets = new ArrayList<>();
                    execute(() -> targets.addAll(repository.categories()), () -> {
                        if (current.get() != this) return;
                        if (targets.isEmpty()) {
                            message("No enabled categories.");
                            return;
                        }
                        String[] labels = new String[targets.size()];
                        for (int i = 0; i < labels.length; i++) labels[i] = targets.get(i)[1];
                        new AlertDialog.Builder(activity).setTitle("Move to category").setItems(labels, (d, index) ->
                                apply(() -> repository.categorize(activity, apps, targets.get(index)[0]),
                                        "Category updated")).show();
                    });
                    break;
                case 4:
                    new AlertDialog.Builder(activity).setTitle("Hide " + apps.size() + " selected apps?")
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton("Hide", (d, i) ->
                                    apply(() -> repository.hide(apps), "Apps hidden")).show();
                    break;
                case 5:
                    uninstall(apps);
                    break;
            }
        }).show();
    }

    private void apply(Operation operation, String result) {
        if (current.get() != this) return;
        finish();
        execute(operation, () -> message(result));
    }

    static ArrayList<String> uninstallPackages(List<App> apps, String launcher) {
        LinkedHashSet<String> packages = new LinkedHashSet<>();
        for (App app : apps) {
            String pkg = LockedAppAction.currentPackage(app.pkg, app.profile);
            if (pkg == null || pkg.equals(launcher)) {
                throw new IllegalArgumentException("Select only apps in this profile, excluding Smart Launcher.");
            }
            packages.add(pkg);
        }
        return new ArrayList<>(packages);
    }

    private void uninstall(List<App> apps) {
        ArrayList<String> packages;
        try {
            packages = uninstallPackages(apps, activity.getPackageName());
        } catch (IllegalArgumentException invalid) {
            message(invalid.getMessage());
            return;
        }
        new AlertDialog.Builder(activity).setTitle("Uninstall " + packages.size() + " packages?")
                .setMessage("Android will ask about each package separately. Cancel a prompt to stop.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Continue", (d, i) -> {
                    finish();
                    Bundle args = new Bundle();
                    args.putStringArrayList("packages", packages);
                    UninstallQueue queue = new UninstallQueue();
                    queue.setArguments(args);
                    activity.getFragmentManager().beginTransaction().add(queue, "mrcool_uninstall").commit();
                }).show();
    }

    // A headless platform fragment owns its request code and survives activity recreation.
    public static final class UninstallQueue extends Fragment {
        private int next;
        private boolean pending;

        @Override public void onCreate(Bundle saved) {
            super.onCreate(saved);
            if (saved != null) {
                next = saved.getInt("next");
                pending = saved.getBoolean("pending");
            }
        }

        @Override public void onSaveInstanceState(Bundle out) {
            super.onSaveInstanceState(out);
            out.putInt("next", next);
            out.putBoolean("pending", pending);
        }

        @Override public void onResume() {
            super.onResume();
            advance();
        }

        private void advance() {
            if (pending || !isResumed() || isRemoving()) return;
            List<String> packages = getArguments().getStringArrayList("packages");
            if (next < packages.size()) {
                try {
                    checkUnlocked(getActivity());
                    Intent intent = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packages.get(next++), null))
                            .putExtra(Intent.EXTRA_RETURN_RESULT, true);
                    pending = true;
                    startActivityForResult(intent, 1);
                    return;
                } catch (RuntimeException unavailable) {
                    Toast.makeText(getActivity(), "Uninstall stopped.", Toast.LENGTH_SHORT).show();
                }
            }
            getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss();
        }

        @Override public void onActivityResult(int request, int result, Intent data) {
            if (request != 1 || !pending) return;
            pending = false;
            if (result != Activity.RESULT_OK) next = Integer.MAX_VALUE;
            advance();
        }
    }
}
