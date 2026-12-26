package com.openbubbles.wear.patch;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.CompositionLocalKt;
import androidx.compose.runtime.MutableState;
import androidx.compose.runtime.ProvidedValue;
import androidx.compose.ui.Modifier;
import com.localob.messaging.app.messaging.GroupMembersKt;
import com.localob.messaging.backend.domain.BackendService;
import com.localob.messaging.backend.domain.Chat;
import java.util.Set;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;

/** Safe external call actions for direct RCS conversations. */
public final class RcsCalls {
    private static final String PHONE_PACKAGE = "com.google.android.dialer";
    static final String MEET_PACKAGE = "com.google.android.apps.tachyon";

    private RcsCalls() { }

    public static String phoneLabel(String original, Composer composer) {
        return RcsChats.peer(RcsChats.currentChat(composer)) == null ? original : "Google Phone";
    }

    public static String actionLabel(String original, Chat chat) {
        if (RcsChats.peer(chat) == null) return original;
        return "Call".equals(original) ? "Google Phone" : "Google Meet";
    }

    public static String videoLabel(String original, Composer composer) {
        Chat chat = RcsChats.currentChat(composer);
        if (RcsGroupMeet.available(chat)) return "Google Meet group call";
        return RcsChats.peer(chat) == null ? original : "Google Meet";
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

    // Settings has its own composition, outside the transcript's chat provider.
    public static void groupMembers(Chat chat, BackendService backend, Set<String> capable,
            Function0<Unit> add, Function0<Unit> leave, Function1<String, Unit> contact,
            Function2<String, String, Unit> message, Modifier modifier, Composer composer,
            int flags, int defaults) {
        if (!RcsChats.isRcs(chat)) {
            GroupMembersKt.GroupMemberList(chat, backend, capable, add, leave, contact, message,
                    modifier, composer, flags, defaults);
            return;
        }
        CompositionLocalKt.CompositionLocalProvider(RcsChats.withChat(new ProvidedValue<?>[0], chat),
                (current, changed) -> {
                    GroupMembersKt.GroupMemberList(chat, backend, capable, add, leave, contact, message,
                            modifier, current, 0, defaults);
                    return Unit.INSTANCE;
                }, composer, 0);
    }

    public static Function0<Unit> memberMenu(Function0<Unit> stock, String address,
            MutableState<Boolean> open, Composer composer) {
        if (!RcsChats.isRcs(RcsChats.currentChat(composer)) || RcsNumbers.phone(address) == null) return stock;
        return () -> {
            open.setValue(true);
            return Unit.INSTANCE;
        };
    }

    public static Function1<Boolean, Unit> memberCalls(String address, Function0<Unit> dismiss,
            Composer composer) {
        String number = RcsNumbers.phone(address);
        if (number == null || !RcsChats.isRcs(RcsChats.currentChat(composer))) return null;
        return new MemberCalls(number, dismiss);
    }

    private static final class MemberCalls implements Function1<Boolean, Unit> {
        private final String number;
        private final Function0<Unit> dismiss;

        MemberCalls(String number, Function0<Unit> dismiss) {
            this.number = number;
            this.dismiss = dismiss;
        }

        @Override public Unit invoke(Boolean video) {
            dismiss.invoke();
            if (Boolean.TRUE.equals(video)) meet(number);
            else dial(number);
            return Unit.INSTANCE;
        }
    }

    public static String memberLabel(String original, Function1<Boolean, Unit> action) {
        if (!(action instanceof MemberCalls)) return original;
        return "FaceTime Video".equals(original) ? "Google Meet" : "Google Phone";
    }

    private static void dial(String peer) {
        Context context = RcsChats.context();
        if (context == null) return;
        // Android's ACTION_DIAL opens the number in the dialer and leaves call initiation to the user.
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", peer, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(new Intent(intent).setPackage(PHONE_PACKAGE));
            return;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            // Devices without Google Phone can still use their configured dialer.
        }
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
            openMeet(context);
        }
    }

    static boolean openMeet(Context context) {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(MEET_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { context.startActivity(launcher); return true; }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(context, "Google Meet is not available", Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
