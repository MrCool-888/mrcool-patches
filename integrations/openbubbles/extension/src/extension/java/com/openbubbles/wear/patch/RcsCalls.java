package com.openbubbles.wear.patch;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.compose.runtime.Composer;
import android.widget.Toast;
import com.localob.messaging.backend.domain.Chat;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/** Safe external call actions for direct RCS conversations. */
public final class RcsCalls {
    private static final String MEET_PACKAGE = "com.google.android.apps.tachyon";

    private RcsCalls() { }

    public static String videoLabel(String original, Composer composer) {
        return RcsChats.peer(RcsChats.currentChat(composer)) == null ? original : "Google Meet";
    }

    public static boolean enabled(boolean stock, Chat chat) {
        return stock || RcsChats.peer(chat) != null;
    }

    public static Function0<Unit> phone(Function0<Unit> stock, Chat chat) {
        String peer = RcsChats.peer(chat);
        return peer == null ? stock : () -> {
            dial(peer);
            return Unit.INSTANCE;
        };
    }

    public static Function0<Unit> video(Function0<Unit> stock, Chat chat) {
        String peer = RcsChats.peer(chat);
        return peer == null ? stock : () -> {
            meet(peer);
            return Unit.INSTANCE;
        };
    }

    private static void dial(String peer) {
        Context context = RcsChats.context();
        if (context == null) return;
        // Android's ACTION_DIAL opens the number in the dialer and leaves call initiation to the user.
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", peer, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { context.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(context, "No phone dialer is available", Toast.LENGTH_SHORT).show();
        }
    }

    private static void meet(String peer) {
        Context context = RcsChats.context();
        if (context == null) return;
        Uri address = Uri.fromParts("tel", peer, null);
        Intent targeted = new Intent(Intent.ACTION_VIEW, address).setPackage(MEET_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(targeted);
        } catch (ActivityNotFoundException | SecurityException error) {
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setPackage(MEET_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { context.startActivity(launcher); }
            catch (ActivityNotFoundException | SecurityException unavailable) {
                Toast.makeText(context, "Google Meet is not available", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
