package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

public final class HiddenApps {
    private static final long HOLD_MILLIS = 2000L;
    private static final String ACTIVITY =
            "ginlemon.flower.preferences.activities.HiddenAppsActivity";

    private HiddenApps() {}

    public static void attachLongPress(ViewGroup categoryBar) {
        if (categoryBar.getChildCount() == 0) return;

        View allApps = categoryBar.getChildAt(0);
        Rect bounds = new Rect();
        Handler handler = new Handler(Looper.getMainLooper());
        int slop = ViewConfiguration.get(categoryBar.getContext()).getScaledTouchSlop();
        float[] down = new float[2];
        boolean[] armed = {false};
        Runnable launch = () -> open(categoryBar.getContext());

        // The category bar handles the whole gesture itself, so listen there and only arm
        // when the press starts on the first (All apps) tab. Returning false keeps taps.
        categoryBar.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    allApps.getHitRect(bounds);
                    armed[0] = bounds.contains((int) event.getX(), (int) event.getY());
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

    private static void open(Context context) {
        Intent intent = new Intent();
        intent.setClassName(context, ACTIVITY);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }
}
