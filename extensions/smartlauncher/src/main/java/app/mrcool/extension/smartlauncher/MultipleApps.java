package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Fragment;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.mrcool.extension.smartlauncher.DrawerRepository.App;

import static app.mrcool.extension.smartlauncher.DrawerRepository.checkUnlocked;

public final class MultipleApps {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    public final Object popup;
    private final Activity activity;
    private final Object home;
    private final int pressed;
    private DrawerRepository repository;

    public MultipleApps(Activity activity, Object popup, Object home, int pressed) {
        this.activity = activity;
        this.popup = popup;
        this.home = home;
        this.pressed = pressed;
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

    public void open() {
        execute(() -> repository = new DrawerRepository(home), this::select);
    }

    private void select() {
        List<App> apps = repository.apps;
        if (apps.isEmpty()) {
            message("No visible apps available.");
            return;
        }
        ListView list = new ListView(activity);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        int size = Math.round(36 * activity.getResources().getDisplayMetrics().density);
        list.setAdapter(new ArrayAdapter<App>(activity, android.R.layout.simple_list_item_multiple_choice, apps) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) super.getView(position, recycled, parent);
                App app = apps.get(position);
                String label = app.label;
                for (App folder : repository.folders) {
                    if (app.parent != null && folder.id == app.parent) label += "  ·  " + folder.label;
                }
                if (LockedAppAction.currentPackage(app.pkg, app.profile) == null) label += "  ·  Other profile";
                row.setText(label);
                Drawable icon;
                try {
                    icon = activity.getPackageManager().getApplicationIcon(app.pkg);
                } catch (android.content.pm.PackageManager.NameNotFoundException missing) {
                    icon = activity.getPackageManager().getDefaultActivityIcon();
                }
                icon.setBounds(0, 0, size, size);
                row.setCompoundDrawablesRelative(icon, null, null, null);
                row.setCompoundDrawablePadding(size / 3);
                return row;
            }
        });
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).id == pressed) {
                list.setItemChecked(i, true);
                list.setSelection(i);
                break;
            }
        }
        AlertDialog picker = new AlertDialog.Builder(activity).setTitle("Select multiple")
                .setView(list).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Actions", null).show();
        Runnable count = () -> {
            int n = list.getCheckedItemCount();
            picker.setTitle(n + " selected");
            picker.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(n > 0);
        };
        count.run();
        list.setOnItemClickListener((parent, view, position, id) -> count.run());
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            ArrayList<App> selection = new ArrayList<>();
            for (int i = 0; i < apps.size(); i++) if (list.isItemChecked(i)) selection.add(apps.get(i));
            if (!selection.isEmpty()) actions(picker, selection);
        });
    }

    private void actions(AlertDialog picker, List<App> apps) {
        String[] choices = {"Add to Home", "Move to folder", "New folder", "Move to category", "Hide", "Uninstall"};
        new AlertDialog.Builder(activity).setTitle(apps.size() + " selected").setItems(choices, (dialog, which) -> {
            switch (which) {
                case 0:
                    try {
                        List<Object> slots = DrawerRepository.placements(activity, apps.size());
                        apply(picker, () -> repository.addToHome(activity, apps, slots), "Added to Home");
                    } catch (IllegalStateException full) {
                        message(full.getMessage());
                    } catch (ReflectiveOperationException | RuntimeException failure) {
                        Log.w("MultipleApps", "Home grid unavailable", failure);
                        message("Could not read the active Home page.");
                    }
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
                            apply(picker, () -> repository.move(apps, folders.get(index).id), "Moved to folder")).show();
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
                                else apply(picker, () -> repository.newFolder(apps, name), "Folder created");
                            }).show();
                    break;
                case 3:
                    List<String[]> targets = new ArrayList<>();
                    execute(() -> targets.addAll(repository.categories()), () -> {
                        if (!picker.isShowing()) return;
                        if (targets.isEmpty()) {
                            message("No enabled categories.");
                            return;
                        }
                        String[] labels = new String[targets.size()];
                        for (int i = 0; i < labels.length; i++) labels[i] = targets.get(i)[1];
                        new AlertDialog.Builder(activity).setTitle("Move to category").setItems(labels, (d, index) ->
                                apply(picker, () -> repository.categorize(activity, apps, targets.get(index)[0]),
                                        "Category updated")).show();
                    });
                    break;
                case 4:
                    new AlertDialog.Builder(activity).setTitle("Hide " + apps.size() + " selected apps?")
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton("Hide", (d, i) ->
                                    apply(picker, () -> repository.hide(apps), "Apps hidden")).show();
                    break;
                case 5:
                    uninstall(picker, apps);
                    break;
            }
        }).show();
    }

    private void apply(AlertDialog picker, Operation operation, String result) {
        if (!picker.isShowing()) return;
        picker.dismiss();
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

    private void uninstall(AlertDialog picker, List<App> apps) {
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
                    picker.dismiss();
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
