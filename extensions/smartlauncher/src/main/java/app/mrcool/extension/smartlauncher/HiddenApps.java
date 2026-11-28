package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.List;
import java.util.WeakHashMap;

public final class HiddenApps {
    private static final long HOLD_MILLIS = 2000L;
    private static final String ACTIVITY =
            "ginlemon.flower.preferences.activities.HiddenAppsActivity";
    private static final String PREFS = "mrcool_hidden_apps";
    private static final String KEY_HIDE_MENU = "hide_menu";
    private static final String TOGGLE_TAG = "mrcool_hidden_apps_toggle";
    private static final int HIDDEN_APPS_ID = 2131952474;
    private static final int APP_PAGE_TITLE_ID = 2131361870;
    private static final WeakHashMap<View, HoldState> HOLD_STATES = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> ATTACHED = new WeakHashMap<>();

    private static Context application;

    private HiddenApps() {}

    public static boolean isEnabled(Context context) {
        Context app = applicationContext(context);
        return app == null || app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_HIDE_MENU, true);
    }

    private static void setEnabled(Context context, boolean enabled) {
        Context app = applicationContext(context);
        if (app != null) {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_HIDE_MENU, enabled).apply();
        }
    }

    private static Context applicationContext(Context context) {
        if (context != null) application = context.getApplicationContext();
        if (application == null) {
            try {
                Method current = Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication");
                application = (Context) current.invoke(null);
            } catch (Throwable ignored) {
            }
        }
        return application;
    }

    /** Adds the on/off switch at the top of the Manage hidden apps screen. */
    public static void installToggle(Activity activity) {
        applicationContext(activity);
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) return;
        View root = content.getChildAt(0);
        if (!(root instanceof LinearLayout)) return;

        LinearLayout layout = (LinearLayout) root;
        if (layout.findViewWithTag(TOGGLE_TAG) != null) return;

        Switch toggle = new Switch(activity);
        toggle.setTag(TOGGLE_TAG);
        toggle.setText("Hide Hidden apps from the App page menu");
        int pad = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        toggle.setPadding(pad, pad, pad, pad);
        toggle.setChecked(isEnabled(activity));
        toggle.setOnCheckedChangeListener((buttonView, checked) -> setEnabled(activity, checked));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        layout.addView(toggle, Math.min(1, layout.getChildCount()), params);
    }

    /** Removes the stock Hidden apps entry while the feature is enabled. */
    public static void filterMenu(Context context, List<?> menu) {
        if (menu == null || !isEnabled(context)) return;
        removeHiddenEntries(menu);
    }

    private static void removeHiddenEntries(List<?> list) {
        for (Iterator<?> iterator = list.iterator(); iterator.hasNext(); ) {
            Object item = iterator.next();
            if (item == null) continue;
            if (isHiddenAppsItem(item)) {
                iterator.remove();
                continue;
            }
            Object entries = readField(item, "a");
            if (entries instanceof List) removeHiddenEntries((List<?>) entries);
        }
    }

    private static boolean isHiddenAppsItem(Object item) {
        Object label = readField(item, "f");
        if (label == null) return false;
        Object resource = readField(label, "a");
        return resource instanceof Integer && (Integer) resource == HIDDEN_APPS_ID;
    }

    private static Object readField(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Long-press handling for the custom-drawn category bar. */
    public static void attachLongPress(ViewGroup categoryBar) {
        attachTitle(categoryBar.getRootView());
        if (categoryBar.getChildCount() == 0) return;

        Rect bounds = new Rect();
        Handler handler = new Handler(Looper.getMainLooper());
        int slop = ViewConfiguration.get(categoryBar.getContext()).getScaledTouchSlop();
        float[] down = new float[2];
        boolean[] armed = {false};
        Runnable launch = () -> open(categoryBar.getContext());

        categoryBar.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    armed[0] = isEnabled(categoryBar.getContext())
                            && isInsideAnyChild(categoryBar, event.getX(), event.getY(), bounds);
                    if (armed[0]) {
                        down[0] = event.getX();
                        down[1] = event.getY();
                        handler.postDelayed(launch, HOLD_MILLIS);
                    }
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (armed[0] && (Math.abs(event.getX() - down[0]) > slop
                            || Math.abs(event.getY() - down[1]) > slop)) {
                        handler.removeCallbacks(launch);
                        armed[0] = false;
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(launch);
                    armed[0] = false;
                    return false;
                default:
                    return false;
            }
        });
    }

    private static boolean isInsideAnyChild(ViewGroup group, float x, float y, Rect bounds) {
        for (int i = 0; i < group.getChildCount(); i++) {
            group.getChildAt(i).getHitRect(bounds);
            if (bounds.contains((int) x, (int) y)) return true;
        }
        return false;
    }

    /** Fallback for app drawer styles without a usable All apps category tab. */
    public static void attachDrawer(View drawer) {
        drawer.post(() -> attachTitle(drawer.getRootView()));
    }

    private static void attachTitle(View root) {
        View title = root.findViewById(APP_PAGE_TITLE_ID);
        if (!(title instanceof TextView)) return;
        if (!isAllAppsView(title, title.getContext())) return;
        if (ATTACHED.put(title, Boolean.TRUE) != null) return;
        title.setOnTouchListener(HiddenApps::handleHold);
    }

    /** Long-press handling for the labelled category tabs. */
    public static boolean handleItemTouch(View view, MotionEvent event) {
        if (!isEnabled(view.getContext())) return false;
        return handleHold(view, event);
    }

    private static boolean handleHold(View view, MotionEvent event) {
        Context context = view.getContext();
        if (!isEnabled(context)) return false;

        HoldState state = HOLD_STATES.get(view);
        if (state == null) {
            state = new HoldState(context);
            HOLD_STATES.put(view, state);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                state.downX = event.getX();
                state.downY = event.getY();
                state.launched = false;
                state.handler.removeCallbacks(state.launch);
                state.handler.postDelayed(state.launch, HOLD_MILLIS);
                return false;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(event.getX() - state.downX) > state.slop
                        || Math.abs(event.getY() - state.downY) > state.slop) {
                    state.handler.removeCallbacks(state.launch);
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                state.handler.removeCallbacks(state.launch);
                boolean launched = state.launched;
                state.launched = false;
                return launched;
            default:
                return false;
        }
    }

    private static boolean isAllAppsView(View view, Context context) {
        if (!(view instanceof TextView)) return false;
        int id = context.getResources().getIdentifier("all_apps", "string", context.getPackageName());
        String expected = id != 0 ? context.getString(id) : "All apps";
        return expected.contentEquals(((TextView) view).getText());
    }

    private static void open(Context context) {
        Intent intent = new Intent();
        intent.setClassName(context, ACTIVITY);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    private static final class HoldState {
        final Handler handler = new Handler(Looper.getMainLooper());
        final int slop;
        final Runnable launch;
        float downX;
        float downY;
        boolean launched;

        HoldState(Context context) {
            slop = ViewConfiguration.get(context).getScaledTouchSlop();
            launch = () -> {
                launched = true;
                open(context);
            };
        }
    }
}
