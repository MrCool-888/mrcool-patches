package com.openbubbles.wear.patch;

import android.content.Context;
import android.content.SharedPreferences;
import com.localob.messaging.backend.db.Database;
import com.localob.messaging.backend.db.GoogleChat;
import com.localob.messaging.backend.db.GoogleMessage;
import com.localob.messaging.backend.db.GoogleMessage_;
import com.localob.messaging.backend.rust.GmConversation;
import com.localob.messaging.backend.rust.GmParticipant;
import io.objectbox.BoxStore;
import io.objectbox.query.Query;
import kotlinx.coroutines.flow.MutableStateFlow;
import kotlinx.coroutines.flow.StateFlowKt;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Recover the display peer of imported, receive-only conversations. Never write to ObjectBox. */
public final class ImportedPairs {
    private ImportedPairs() {}
    private static final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> pending;
    static final MutableStateFlow<Map<String, String>> resolved =
            StateFlowKt.MutableStateFlow(Collections.emptyMap());
    private static final int UNKNOWN = 0, DIRECT = 1, GROUP = 2;

    private static SharedPreferences kinds(Context context) {
        return context.getSharedPreferences("ob_linked_pair_kind", Context.MODE_PRIVATE);
    }

    // The host retains the member list but discards Google's direct/group bit.
    // Record only the conversation ID and type for ambiguous two-address imports.
    public static void observe(GmConversation conversation) {
        Context context = RcsChats.context();
        if (context == null || conversation.getParticipants().isEmpty()) return;
        String id = conversation.getId();
        if (id == null || id.isEmpty()) return;
        List<GmParticipant> people = conversation.getParticipants();
        int kind = UNKNOWN;
        if (people.size() == 2 && !people.get(0).isMe() && !people.get(1).isMe())
            kind = conversation.isGroup() ? GROUP : DIRECT;
        SharedPreferences prefs = kinds(context);
        if (prefs.getInt(id, UNKNOWN) == kind) return;
        if (kind == UNKNOWN) prefs.edit().remove(id).apply();
        else prefs.edit().putInt(id, kind).apply();
        schedule();
    }

    static synchronized void schedule() {
        if (pending != null) pending.cancel(false);
        pending = worker.schedule(ImportedPairs::scan, 500, TimeUnit.MILLISECONDS);
    }

    static String self(GoogleChat chat, List<String> people) {
        if (people.size() != 2 || !chat.isRcs()) return null;
        String key = pairKey(chat.getConversationId(), people);
        return key == null ? null : resolved.getValue().get(key);
    }

    // An iMessage copy has a different GUID. Reuse evidence only for the
    // identical full pair, never for one matching number or a name.
    static String convertedSelf(List<String> people) {
        String key = pairKey(":imessage", people);
        return key == null ? null : resolved.getValue().get(key);
    }

    static String pairKey(String id, List<String> people) {
        if (id == null || id.isEmpty() || people.size() != 2) return null;
        String a = RcsNumbers.phone(people.get(0)), b = RcsNumbers.phone(people.get(1));
        if (a == null || b == null) return null;
        a = RcsNumbers.key(a);
        b = RcsNumbers.key(b);
        if (a.equals(b)) return null;
        return id + ":" + (a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a);
    }

    static final class Evidence {
        private final Map<String, String> direct = new HashMap<>(), candidates = new HashMap<>();
        private final Map<String, Set<String>> peers = new HashMap<>();
        private final Set<String> senders = new HashSet<>();
        private final Map<String, String> convertedKeys = new HashMap<>();

        void add(String id, List<String> people, Boolean group, String... incoming) {
            String pair = pairKey(id, people);
            if (pair == null || Boolean.TRUE.equals(group)) return;
            String a = RcsNumbers.key(RcsNumbers.phone(people.get(0)));
            String b = RcsNumbers.key(RcsNumbers.phone(people.get(1)));
            String sender = null;
            for (String raw : incoming) {
                String number = RcsNumbers.phone(raw);
                if (number == null) return;
                String key = RcsNumbers.key(number);
                if (!key.equals(a) && !key.equals(b)) return;
                senders.add(key);
                if (sender != null && !sender.equals(key)) return;
                sender = key;
            }
            if (sender == null) return;
            String self = sender.equals(a) ? b : a;
            convertedKeys.put(pair, pairKey(":imessage", people));
            if (Boolean.FALSE.equals(group)) direct.put(pair, self);
            else candidates.put(pair, self);
            peers.computeIfAbsent(self, ignored -> new HashSet<>()).add(sender);
        }

        Map<String, String> withConvertedPairs() {
            Map<String, String> result = resolve();
            Map<String, String> aliases = new HashMap<>();
            for (Map.Entry<String, String> row : result.entrySet()) {
                aliases.merge(convertedKeys.get(row.getKey()), row.getValue(), (a, b) -> a.equals(b) ? a : "");
            }
            aliases.values().removeIf(String::isEmpty);
            result.putAll(aliases);
            return result;
        }

        Map<String, String> resolve() {
            // Pre-patch rows have no type bit. Require one common non-sender across
            // at least three different peers, and restrict it to the supporting pairs.
            Map<String, String> result = new HashMap<>(direct);
            String likely = null;
            for (String line : peers.keySet()) {
                if (peers.get(line).size() < 3 || senders.contains(line)) continue;
                if (likely != null) return result;
                likely = line;
            }
            if (likely != null) for (Map.Entry<String, String> row : candidates.entrySet()) {
                if (likely.equals(row.getValue())) result.put(row.getKey(), likely);
            }
            return result;
        }
    }

    private static void scan() {
        Context context = RcsChats.context();
        if (context == null || PatchSettings.rcsNumber(context) != null) return;
        try {
            BoxStore store = Database.INSTANCE.getStore();
            SharedPreferences prefs = kinds(context);
            Evidence evidence = new Evidence();
            String known = LinkedLine.confirmed();
            for (GoogleChat chat : Database.INSTANCE.getGoogleChats().getAll()) {
                if (!chat.isRcs() || chat.isGone() || chat.getDateDeleted() != null ||
                        chat.getId() <= 0 || chat.getAddresses().size() != 2) continue;
                String id = chat.getConversationId();
                if (pairKey(id, chat.getAddresses()) == null) continue;
                int kind = prefs.getInt(id, UNKNOWN);
                if (kind == GROUP || RcsNumbers.visible(chat.getAddresses(), known).size() == 1) continue;
                List<GoogleChat.Member> members = chat.getMembers$local_ob_backend_release();
                if (members.size() != 2 || members.get(0).isMe() || members.get(1).isMe()) continue;
                try (Query<GoogleMessage> query = Database.INSTANCE.getGoogleMessages().query(
                        GoogleMessage_.chatId.equal(chat.getId()).and(GoogleMessage_.isFromMe.equal(false))
                                .and(GoogleMessage_.dateDeleted.isNull())).build()) {
                    evidence.add(id, chat.getAddresses(), kind == DIRECT ? Boolean.FALSE : null,
                            query.property(GoogleMessage_.sender).distinct().findStrings());
                }
            }
            Map<String, String> next = evidence.withConvertedPairs();
            if (store == Database.INSTANCE.getStore() && !next.equals(resolved.getValue())) {
                resolved.setValue(Collections.unmodifiableMap(next));
                RcsInbox.invalidate();
                InboxArchive.refresh();
            }
        } catch (RuntimeException unavailable) { /* Retry when the linked inbox changes. */ }
    }
}
