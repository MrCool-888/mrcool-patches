package app.mrcool.extension.smartlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

public final class HomeScreenAutoLock extends BroadcastReceiver
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String PREVENT_CHANGES = "PreventChanges";
    private static final String UNLOCKED_AT = "unlockedAt";
    private static final String BOOT_COUNT = "bootCount";

    private final SharedPreferences launcherPrefs;
    private final SharedPreferences sessionPrefs;
    private final PowerManager power;
    private final long timeoutMillis;
    private final boolean lockOnScreenOff;
    private final int bootCount;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::checkTimeout;
    private long unlockedAt;

    public static void install(Context context, int timeoutMinutes, boolean lockOnScreenOff) {
        new HomeScreenAutoLock(context, timeoutMinutes, lockOnScreenOff);
    }

    private HomeScreenAutoLock(Context context, int timeoutMinutes, boolean lockOnScreenOff) {
        launcherPrefs = context.getSharedPreferences(context.getPackageName(), Context.MODE_PRIVATE);
        sessionPrefs = context.getSharedPreferences("mrcool_home_screen_auto_lock", Context.MODE_PRIVATE);
        power = context.getSystemService(PowerManager.class);
        timeoutMillis = timeoutMinutes * 60_000L;
        this.lockOnScreenOff = lockOnScreenOff;
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);

        IntentFilter filter = new IntentFilter();
        if (lockOnScreenOff) filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (timeoutMillis != 0) filter.addAction(Intent.ACTION_SCREEN_ON);
        context.registerReceiver(this, filter);
        launcherPrefs.registerOnSharedPreferenceChangeListener(this);

        unlockedAt = sessionPrefs.getLong(UNLOCKED_AT, -1);
        if (isLocked()) {
            endSession();
        } else if (unlockedAt < 0) {
            startSession();
        } else if (lockOnScreenOff || sessionPrefs.getInt(BOOT_COUNT, -1) != bootCount) {
            // A new process may have missed screen-off, and elapsed time resets on reboot.
            lock();
        } else {
            checkTimeout();
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
            lock();
        } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
            checkTimeout();
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences preferences, String key) {
        if (key != null && !PREVENT_CHANGES.equals(key)) return;

        if (isLocked()) {
            endSession();
        } else {
            startSession();
        }
    }

    private void startSession() {
        if (lockOnScreenOff && !power.isInteractive()) {
            lock();
            return;
        }
        unlockedAt = SystemClock.elapsedRealtime();
        sessionPrefs.edit().putLong(UNLOCKED_AT, unlockedAt).putInt(BOOT_COUNT, bootCount).apply();
        checkTimeout();
    }

    private void endSession() {
        handler.removeCallbacks(timeout);
        sessionPrefs.edit().remove(UNLOCKED_AT).remove(BOOT_COUNT).apply();
        unlockedAt = -1;
    }

    private void checkTimeout() {
        handler.removeCallbacks(timeout);
        if (timeoutMillis == 0 || unlockedAt < 0 || isLocked()) return;

        long remaining = unlockedAt + timeoutMillis - SystemClock.elapsedRealtime();
        if (remaining <= 0) {
            lock();
        } else {
            handler.postDelayed(timeout, remaining);
        }
    }

    private boolean isLocked() {
        try {
            return launcherPrefs.getBoolean(PREVENT_CHANGES, false);
        } catch (ClassCastException legacyValue) {
            return Boolean.parseBoolean(String.valueOf(launcherPrefs.getAll().get(PREVENT_CHANGES)));
        }
    }

    private void lock() {
        if (!isLocked()) {
            launcherPrefs.edit().putBoolean(PREVENT_CHANGES, true).apply();
        }
    }
}
