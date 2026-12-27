package com.openbubbles.wear.patch;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.localob.messaging.app.notifications.GoogleMessagesNotification;
import com.localob.messaging.backend.gmessages.GoogleMessages;
import com.localob.messaging.backend.rust.GmEnd;
import java.util.function.Supplier;

/** A bounded, opt-in retry of the host's existing "use here" action. */
public final class RcsRecovery {
    private static final String ENABLED = "enabled", LAST = "last_attempt";
    static final long GRACE = 12_000, CHECK = 20_000, COOLDOWN = 30 * 60_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final RcsRecovery process = new RcsRecovery();
    private GoogleMessages.State pending;
    private boolean connected;

    // Observe the original state before the host maps Connecting and Connected
    // to the same Boolean. This also catches a manual "Use here" reconnect.
    public static void onState(GoogleMessages.State state) {
        Context app = RcsChats.context();
        if (app != null) process.transition(state, () -> GoogleMessagesNotification.INSTANCE.cancel(app));
    }

    synchronized void transition(GoogleMessages.State state, Runnable clearWarning) {
        boolean ready = state instanceof GoogleMessages.State.Connected;
        if (ready && !connected) clearWarning.run();
        connected = ready;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("ob_rcs_recovery", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) { return prefs(context).getBoolean(ENABLED, false); }

    static void enable(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply();
        if (enabled && conflict(state())) onConflict(GoogleMessagesNotification.INSTANCE, context);
    }

    private static GoogleMessages.State state() {
        return GoogleMessages.INSTANCE.getState().getValue();
    }

    static boolean conflict(GoogleMessages.State value) {
        return value instanceof GoogleMessages.State.Ended &&
                ((GoogleMessages.State.Ended) value).getWhy() instanceof GmEnd.InUseElsewhere;
    }

    // The patch supplies the call to the original synthetic notification accessor.
    private static void showOriginal(GoogleMessagesNotification host, Context context) {
        throw new AssertionError("Missing Google Messages notification adapter");
    }

    public static void onConflict(GoogleMessagesNotification host, Context context) {
        if (!enabled(context)) {
            showOriginal(host, context);
            return;
        }
        Context app = context.getApplicationContext();
        MAIN.post(() -> process.schedule(app, RcsRecovery::state,
                () -> GoogleMessages.INSTANCE.takeBack(), () -> showOriginal(host, app)));
    }

    // Called on the main looper. The observed state instance identifies a single
    // conflict. Never act on a different connection after sign-out or a manual retry.
    void schedule(Context app, Supplier<GoogleMessages.State> current, Runnable retry, Runnable warn) {
        GoogleMessages.State observed = current.get();
        if (!conflict(observed) || pending == observed) return;
        if (!enabled(app) || coolingDown(app)) {
            warn.run();
            return;
        }
        pending = observed;
        MAIN.postDelayed(() -> {
            if (pending != observed) return;
            pending = null;
            if (current.get() != observed) return;
            if (!enabled(app) || coolingDown(app)) {
                warn.run();
                return;
            }
            prefs(app).edit().putLong(LAST, android.os.SystemClock.elapsedRealtime()).apply();
            try {
                retry.run();
            } catch (RuntimeException failed) {
                if (current.get() == observed) warn.run();
                return;
            }
            // A fresh conflict goes through the normal collector immediately during
            // cooldown. Also handle a no-op retry where the state never changed.
            MAIN.postDelayed(() -> {
                if (current.get() == observed) warn.run();
            }, CHECK);
        }, GRACE);
    }

    private static boolean coolingDown(Context context) {
        long last = prefs(context).getLong(LAST, 0L);
        long elapsed = android.os.SystemClock.elapsedRealtime() - last;
        return last > 0 && elapsed >= 0 && elapsed < COOLDOWN;
    }
}
