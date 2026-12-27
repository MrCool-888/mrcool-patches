package com.openbubbles.wear.patch;

import android.content.Context;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.CompositionLocalKt;
import androidx.compose.runtime.ProvidableCompositionLocal;
import androidx.compose.runtime.ProvidedValue;
import com.localob.messaging.app.messaging.ContactPickerState;
import com.localob.messaging.app.messaging.composer.MessageComposerState;
import com.localob.messaging.app.theme.MessagingThemeKt;
import com.localob.messaging.backend.db.GoogleChat;
import com.localob.messaging.backend.db.GoogleMessage;
import com.localob.messaging.backend.domain.Chat;
import com.localob.messaging.backend.domain.DerivedStateFlow;
import com.localob.messaging.backend.domain.Message;
import com.localob.messaging.backend.domain.MergedChat;
import com.localob.messaging.backend.domain.MorpheRcsRoute;
import com.localob.messaging.backend.rust.GmTransport;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.WeakHashMap;
import kotlinx.coroutines.flow.FlowKt;
import kotlinx.coroutines.flow.StateFlow;

/** Presentation only. The backend retains its original members, conversation ID and routing. */
public final class RcsChats {
    private static final ProvidableCompositionLocal<Chat> CHAT =
            CompositionLocalKt.staticCompositionLocalOf(() -> null);
    private static final ProvidableCompositionLocal<Boolean> RCS =
            CompositionLocalKt.staticCompositionLocalOf(() -> null);
    private static final ProvidableCompositionLocal<ContactPickerState> PICKER =
            CompositionLocalKt.staticCompositionLocalOf(() -> null);
    private static final WeakHashMap<Chat, WeakReference<StateFlow<List<String>>>> flows =
            new WeakHashMap<>();
    private static volatile Context application;
    private static volatile String deviceNumber;

    private RcsChats() {}

    public static synchronized void initialize(Context context) {
        if (application != null) return;
        application = context.getApplicationContext();
        InboxArchive.load(application);
        ContactAliases.start(application);
        // No new permissions. Some linked phones have no SIM or do not expose their number.
        new Thread(() -> {
            deviceNumber = readDeviceNumber(application);
            LinkedLine.confirmed();
        }, "RCS line lookup").start();
    }

    @SuppressWarnings("deprecation")
    private static String readDeviceNumber(Context context) {
        try {
            int id = SubscriptionManager.getDefaultSmsSubscriptionId();
            if (SubscriptionManager.isValidSubscriptionId(id)) {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    String number = RcsNumbers.phone(context.getSystemService(SubscriptionManager.class)
                            .getPhoneNumber(id));
                    if (number != null) return number;
                }
                return RcsNumbers.phone(context.getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(id).getLine1Number());
            }
        } catch (RuntimeException unavailable) {
            // The user can enter a linked phone's number in Morphe settings instead.
        }
        return null;
    }

    public static Context context() { return application; }

    public static ProvidedValue<?>[] withChat(ProvidedValue<?>[] values, Chat chat) {
        ProvidedValue<?>[] result = Arrays.copyOf(values, values.length + 1);
        result[values.length] = CHAT.provides(chat);
        return result;
    }

    public static Chat currentChat(Composer composer) { return composer.consume(CHAT); }

    public static ProvidedValue<?>[] draftValues(ProvidedValue<?> sms, ContactPickerState picker, Chat chat) {
        return new ProvidedValue<?>[] { sms, PICKER.provides(picker), CHAT.provides(chat) };
    }

    // Use the composer's live route rather than the transport of the last received message.
    public static String placeholder(MessageComposerState state, Composer composer) {
        if (application == null || !PatchSettings.showMessageType(application)) return "Message";
        Chat chat = currentChat(composer);
        boolean sms = Boolean.TRUE.equals(composer.consume(MessagingThemeKt.getLocalIsSms()));
        boolean group;
        if (chat == null) {
            ContactPickerState picker = composer.consume(PICKER);
            if (picker == null || picker.getSelected().isEmpty()) return "Message";
            group = picker.getSelected().size() > 1;
        } else {
            if (isRcs(chat)) return "RCS";
            group = chat.isGroup();
        }
        if (!sms) return "iMessage";
        String subject = state.getSubject();
        boolean media = !state.getAttachments().isEmpty() || !state.getKlipyStickers().isEmpty()
                || !state.getStickersMade().isEmpty() || !state.getStickersUsed().isEmpty()
                || state.getPickedApp() != null;
        return group || media || (subject != null && !subject.isEmpty()) ? "MMS" : "SMS";
    }

    // Keep the host SMS flag. Supply a separate value for each row, including thread replies.
    public static ProvidedValue<?>[] messageValues(ProvidableCompositionLocal<Boolean> sms,
            Boolean isSms, Message message) {
        boolean rcs = false;
        if (message instanceof GoogleMessage && Boolean.TRUE.equals(message.isFromMe())) {
            GoogleMessage google = (GoogleMessage) message;
            GmTransport transport = google.getTransport$local_ob_backend_release();
            if (transport != null) {
                rcs = transport == GmTransport.RCS;
            } else {
                // Restored rows may lack per-message transport.
                GoogleChat chat = google.getChat().getTarget();
                rcs = chat != null && chat.isRcs();
            }
        }
        return new ProvidedValue<?>[] {sms.provides(isSms), RCS.provides(rcs)};
    }

    // Reuse the original sentBubbleColors branch, including the active theme's contrast logic.
    public static boolean useSmsAccent(boolean sms) {
        return sms && (application == null || PatchSettings.rcsBubbleColor(application) != PatchSettings.FOLLOW_THEME);
    }

    // Only called on the outgoing SMS-family fill path. Compose packs sRGB in the high word.
    public static long bubbleColor(long original, Composer composer) {
        Boolean rcs = composer.consume(RCS);
        if (rcs == null) rcs = isRcs(currentChat(composer));
        if (!rcs || application == null) return original;
        int argb = PatchSettings.rcsBubbleColor(application);
        return argb == 0 || argb == PatchSettings.FOLLOW_THEME ? original : ((long) argb) << 32;
    }

    // The inbox can supply GoogleChat directly. Opening even a single thread through
    // MergedBackendService.chatById wraps it. Only examine the currently routed member.
    private static GoogleChat linkedChat(Chat chat) {
        if (chat instanceof MergedChat) chat = MorpheRcsRoute.thread((MergedChat) chat);
        return chat instanceof GoogleChat ? (GoogleChat) chat : null;
    }

    private static GoogleChat googleRoute(Chat chat) {
        GoogleChat google = linkedChat(chat);
        return google != null && google.isRcs() ? google : null;
    }

    static boolean isRcs(Chat chat) { return googleRoute(chat) != null; }

    static List<String> visible(GoogleChat chat, List<String> participants) {
        if (chat == null || participants.size() < 2) return participants;
        String self = application == null ? null : PatchSettings.rcsNumber(application);
        if (self == null) {
            for (GoogleChat.Member member : chat.getMembers$local_ob_backend_release()) {
                if (member.isMe()) {
                    self = RcsNumbers.phone(member.getAddress());
                    if (self != null) break;
                }
            }
        }
        if (self != null) return RcsNumbers.visible(participants, self);
        self = LinkedLine.confirmed();
        List<String> result = RcsNumbers.visible(participants, self != null ? self : deviceNumber);
        if (result != participants) return result;
        return RcsNumbers.visible(participants, ImportedPairs.self(chat, participants));
    }

    public static String peer(Chat chat) {
        GoogleChat google = googleRoute(chat);
        if (google == null) return null;
        List<String> people = visible(google, chat.getParticipantsFlow().getValue());
        return people.size() == 1 ? RcsNumbers.phone(people.get(0)) : null;
    }

    public static boolean isGroup(Chat chat) {
        if (!chat.isGroup()) return false;
        GoogleChat linked = linkedChat(chat);
        return linked == null || visible(linked, chat.getParticipantsFlow().getValue()).size() != 1;
    }

    public static StateFlow<List<String>> handles(Chat chat) {
        return linkedChat(chat) != null ? participants(chat) : chat.getHandlesFlow();
    }

    public static StateFlow<List<String>> participants(Chat chat) {
        if (linkedChat(chat) == null) return chat.getParticipantsFlow();
        synchronized (flows) {
            WeakReference<StateFlow<List<String>>> entry = flows.get(chat);
            StateFlow<List<String>> flow = entry == null ? null : entry.get();
            if (flow == null) {
                StateFlow<List<String>> source = chat.getParticipantsFlow();
                flow = new DerivedStateFlow<>(() -> visible(linkedChat(chat), source.getValue()),
                        FlowKt.combine(source, ImportedPairs.resolved,
                                (list, ignored, continuation) -> visible(linkedChat(chat), list)));
                flows.put(chat, new WeakReference<>(flow));
            }
            return flow;
        }
    }
}
