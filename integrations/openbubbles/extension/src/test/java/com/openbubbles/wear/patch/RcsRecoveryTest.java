package com.openbubbles.wear.patch;

import android.app.Application;
import android.content.Context;
import android.os.Looper;
import com.localob.messaging.backend.gmessages.GoogleMessages.State;
import com.localob.messaging.backend.rust.GmEnd;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32, manifest = Config.NONE, application = Application.class,
        instrumentedPackages = {"com.localob.messaging", "kotlinx.datetime", "androidx.core.app"})
@LooperMode(LooperMode.Mode.PAUSED)
public class RcsRecoveryTest {
    private Context app;
    private State state;
    private RcsRecovery recovery;
    private int retries, warnings;

    @Before public void reset() {
        app = RuntimeEnvironment.getApplication();
        RcsRecovery.prefs(app).edit().clear().apply();
        recovery = new RcsRecovery();
        state = new State.Ended(GmEnd.InUseElsewhere.INSTANCE);
    }

    private void optIn() { RcsRecovery.prefs(app).edit().putBoolean("enabled", true).apply(); }
    private void advance(long ms) { shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS); }
    private void conflict() { recovery.schedule(app, () -> state, () -> retries++, () -> warnings++); }

    @Test public void successfulManualOrAutomaticReconnectCancelsOnlyTheConflictAlert() {
        android.app.NotificationManager manager = app.getSystemService(android.app.NotificationManager.class);
        manager.createNotificationChannel(new android.app.NotificationChannel("test", "Test",
                android.app.NotificationManager.IMPORTANCE_DEFAULT));
        android.app.Notification alert = new android.app.Notification.Builder(app, "test")
                .setSmallIcon(android.R.drawable.ic_dialog_info).build();
        manager.notify(-61, alert);
        manager.notify(42, alert);
        Runnable clear = () -> com.localob.messaging.app.notifications.GoogleMessagesNotification.INSTANCE.cancel(app);
        recovery.transition(state, clear);
        assertEquals(2, manager.getActiveNotifications().length);
        recovery.transition(new State.Connected(null), clear);
        assertEquals(1, manager.getActiveNotifications().length);
        assertEquals(42, manager.getActiveNotifications()[0].getId());
        recovery.transition(new State.Connected(10), () -> fail("Repeated progress is not a reconnect"));
    }

    @Test public void enabledByDefaultAndExplicitOffUsesNativeWarning() {
        assertTrue(RcsRecovery.enabled(app));
        RcsRecovery.prefs(app).edit().putBoolean("enabled", false).apply();
        assertFalse(RcsRecovery.enabled(app));
        conflict();
        assertEquals(1, warnings);
        advance(60_000);
        assertEquals(0, retries);
    }

    @Test public void onlyOneRetryAndNoWarningAfterSuccess() {
        optIn();
        conflict();
        conflict();
        advance(RcsRecovery.GRACE - 1);
        assertEquals(0, retries);
        advance(1);
        assertEquals(1, retries);
        state = new State.Connected(null);
        advance(RcsRecovery.CHECK);
        assertEquals(0, warnings);
        state = new State.Ended(GmEnd.InUseElsewhere.INSTANCE);
        conflict();
        advance(RcsRecovery.GRACE);
        assertEquals(2, retries);
        // A repeated notification carrying the same unresolved conflict cannot retry it.
        conflict();
        advance(RcsRecovery.GRACE + RcsRecovery.CHECK);
        assertEquals(2, retries);
        assertEquals(1, warnings);
    }

    @Test public void distinctConflictIsEligibleImmediatelyAfterPreviousAttemptByDefault() {
        assertTrue(RcsRecovery.enabled(app));
        state = new State.Ended(GmEnd.InUseElsewhere.INSTANCE);
        conflict();
        advance(RcsRecovery.GRACE);
        assertEquals(1, retries);
        state = new State.Ended(GmEnd.InUseElsewhere.INSTANCE);
        conflict();
        advance(RcsRecovery.GRACE - 1);
        assertEquals(1, retries);
        advance(1);
        assertEquals(2, retries);
    }

    @Test public void unchangedConflictRestoresWarning() {
        optIn();
        conflict();
        advance(RcsRecovery.GRACE + RcsRecovery.CHECK);
        assertEquals(1, retries);
        assertEquals(1, warnings);
    }

    @Test public void signOutAndManualReconnectCancelPendingRecovery() {
        optIn();
        conflict();
        state = State.Unlinked.INSTANCE;
        advance(RcsRecovery.GRACE);
        conflict();
        state = new State.Ended(GmEnd.InUseElsewhere.INSTANCE);
        conflict();
        state = new State.Connected(null);
        advance(60_000);
        assertEquals(0, retries);
        assertEquals(0, warnings);
    }

    @Test public void disablingDuringGraceShowsWarningInsteadOfRetrying() {
        optIn();
        conflict();
        RcsRecovery.enable(app, false);
        advance(RcsRecovery.GRACE);
        assertEquals(0, retries);
        assertEquals(1, warnings);
    }

    @Test public void errorInRetryShowsWarning() {
        optIn();
        recovery.schedule(app, () -> state, () -> { throw new IllegalStateException(); }, () -> warnings++);
        advance(60_000);
        assertEquals(1, warnings);
    }
}
