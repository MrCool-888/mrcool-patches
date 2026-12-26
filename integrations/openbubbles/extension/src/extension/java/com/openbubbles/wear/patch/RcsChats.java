package com.openbubbles.wear.patch;

import android.content.Context;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.CompositionLocalKt;
import androidx.compose.runtime.ProvidableCompositionLocal;
import androidx.compose.runtime.ProvidedValue;
import com.localob.messaging.backend.db.GoogleChat;
import com.localob.messaging.backend.db.GoogleMessage;
import com.localob.messaging.backend.domain.Chat;
import com.localob.messaging.backend.domain.DerivedStateFlow;
import com.localob.messaging.backend.domain.Message;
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
    private static final WeakHashMap<GoogleChat, WeakReference<StateFlow<List<String>>>> flows =
            new WeakHashMap<>();
    private static Context application;
    private static volatile String deviceNumber;

    private RcsChats() {}

    public static void initialize(Context context) {
        application = context.getApplicationContext();
        // No new permissions. Some linked phones have no SIM or do not expose their number.
        new Thread(() -> deviceNumber = readDeviceNumber(context), "RCS line lookup").start();
    }

    @SuppressWarnings("deprecation")
    private static String readDeviceNumber(Context context) {
        try {
            int id = SubscriptionManager.getDefaultSmsSubscriptionId();
            if (SubscriptionManager.isValidSubscriptionId(id)) {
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

    // Only called on the outgoing SMS-family fill path. Compose packs sRGB in the high word.
    public static long bubbleColor(long original, Composer composer) {
        Boolean rcs = composer.consume(RCS);
        if (rcs == null) rcs = isRcs(currentChat(composer));
        if (!rcs || application == null) return original;
        int argb = PatchSettings.rcsBubbleColor(application);
        return argb == 0 ? original : ((long) argb) << 32;
    }

    private static boolean isRcs(Chat chat) {
        return chat instanceof GoogleChat && ((GoogleChat) chat).isRcs();
    }

    private static List<String> visible(GoogleChat chat, List<String> participants) {
        if (!chat.isRcs() || participants.size() != 2) return participants;
        String self = application == null ? null : PatchSettings.rcsNumber(application);
        if (self == null) {
            for (GoogleChat.Member member : chat.getMembers$local_ob_backend_release()) {
                if (member.isMe()) {
                    self = RcsNumbers.phone(member.getAddress());
                    if (self != null) break;
                }
            }
        }
        return RcsNumbers.direct(participants, self != null ? self : deviceNumber);
    }

    public static String peer(Chat chat) {
        if (!isRcs(chat)) return null;
        List<String> people = visible((GoogleChat) chat, chat.getParticipantsFlow().getValue());
        return people.size() == 1 ? RcsNumbers.phone(people.get(0)) : null;
    }

    public static boolean isGroup(Chat chat) {
        return chat.isGroup() && peer(chat) == null;
    }

    public static StateFlow<List<String>> handles(Chat chat) {
        return isRcs(chat) ? participants(chat) : chat.getHandlesFlow();
    }

    public static StateFlow<List<String>> participants(Chat chat) {
        if (!isRcs(chat)) return chat.getParticipantsFlow();
        GoogleChat google = (GoogleChat) chat;
        synchronized (flows) {
            WeakReference<StateFlow<List<String>>> entry = flows.get(google);
            StateFlow<List<String>> flow = entry == null ? null : entry.get();
            if (flow == null) {
                StateFlow<List<String>> source = google.getParticipantsFlow();
                flow = new DerivedStateFlow<>(() -> visible(google, source.getValue()),
                        FlowKt.map(source, (list, continuation) -> visible(google, list)));
                flows.put(google, new WeakReference<>(flow));
            }
            return flow;
        }
    }
}
