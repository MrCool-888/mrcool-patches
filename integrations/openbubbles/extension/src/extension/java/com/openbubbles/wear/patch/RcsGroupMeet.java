package com.openbubbles.wear.patch;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.CompositionLocalKt;
import androidx.compose.runtime.ProvidableCompositionLocal;
import androidx.compose.runtime.ProvidedValue;
import androidx.compose.ui.platform.AndroidCompositionLocals_androidKt;
import com.localob.messaging.app.messaging.composer.MessageComposerState;
import com.localob.messaging.backend.domain.Chat;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/** Group calls use Meet's contact picker or a link the user sends to this conversation. */
public final class RcsGroupMeet {
    private static final ProvidableCompositionLocal<MessageComposerState> DRAFT =
            CompositionLocalKt.staticCompositionLocalOf(() -> null);
    private static final Pattern LINK = Pattern.compile(
            "(?i)(?:https://)?meet\\.google\\.com/([a-z]{3}-[a-z]{4}-[a-z]{3})/?(?:[?#]\\S*)?");

    private RcsGroupMeet() {}

    public static ProvidedValue<?>[] conversation(ProvidedValue<?>[] values, Chat chat,
            MessageComposerState draft) {
        ProvidedValue<?>[] scoped = RcsChats.withChat(values, chat);
        ProvidedValue<?>[] result = Arrays.copyOf(scoped, scoped.length + 1);
        result[scoped.length] = DRAFT.provides(draft);
        return result;
    }

    public static boolean available(Chat chat) {
        return RcsChats.isRcs(chat) && RcsChats.participants(chat).getValue().size() > 1;
    }

    public static boolean enabled(boolean stock, Chat chat) {
        return available(chat) || RcsCalls.enabled(stock, chat);
    }

    public static Function0<Unit> video(Function0<Unit> stock, Chat chat, Composer composer) {
        if (!available(chat)) return RcsCalls.video(stock, chat);
        View anchor = composer.consume(AndroidCompositionLocals_androidKt.getLocalView());
        MessageComposerState draft = composer.consume(DRAFT);
        return () -> {
            if (anchor.isAttachedToWindow() && available(chat) && startMeeting() && draft != null)
                invite(anchor, draft);
            return Unit.INSTANCE;
        };
    }

    // Do not target one participant or pass the roster to another application.
    // Meet owns meeting creation. A user can copy its link and return to this draft.
    private static boolean startMeeting() {
        Context context = RcsChats.context();
        if (context == null) return false;
        Intent create = new Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.google.com/new"))
                .setPackage(RcsCalls.MEET_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(create);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return RcsCalls.openMeet(context);
        }
    }

    private static void invite(View anchor, MessageComposerState draft) {
        Context context = anchor.getContext();
        EditText input = new EditText(context);
        input.setHint("https://meet.google.com/abc-defg-hij");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine();
        FrameLayout container = new FrameLayout(context);
        int padding = Math.round(22 * context.getResources().getDisplayMetrics().density);
        container.setPadding(padding, 0, padding, 0);
        container.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Invite group to Google Meet")
                .setMessage("Paste a link from Meet. You can review the invitation before sending.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add to draft", null)
                .show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(view -> {
            Matcher match = LINK.matcher(input.getText().toString().trim());
            if (!match.matches()) {
                input.setError("Paste a Google Meet link with a meeting code");
                return;
            }
            if (anchor.isAttachedToWindow()) {
                String link = "https://meet.google.com/" + match.group(1);
                draft.getFieldState().edit(buffer -> {
                    int end = buffer.getLength();
                    buffer.replace(end, end, end == 0 ? link : "\n" + link);
                    buffer.placeCursorAfterCharAt(buffer.getLength() - 1);
                    return Unit.INSTANCE;
                });
            }
            dialog.dismiss();
        });
    }
}
