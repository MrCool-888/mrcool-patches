package com.openbubbles.wear.patch;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;

/** Fill the backing before the host draws its circular photos and initials. */
public final class RcsNotification {
    private RcsNotification() {}

    public static void background(Canvas canvas, int original) {
        Context context = RcsChats.context();
        boolean dark = context != null && (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        canvas.drawColor(original == -1 ? (dark ? 0xff323234 : 0xffe5e5ea) : original);
    }
}
