package com.openbubbles.wear.patch;

import com.localob.messaging.backend.db.Chat;
import com.localob.messaging.backend.db.Database;
import com.localob.messaging.backend.db.GoogleChat;
import com.localob.messaging.backend.db.Handle;
import com.localob.messaging.backend.db.StoredChat;
import io.objectbox.BoxStore;
import io.objectbox.reactive.DataSubscription;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Inbox visibility only. Never change stored members, send routes or message history. */
public final class RcsInbox {
    private RcsInbox() {}

    // Match the complete backend roster, before either UI truncates it for display.
    static Set<String> people(List<String> addresses) {
        return people(addresses, java.util.Collections.emptyMap());
    }

    static Set<String> people(List<String> addresses, Map<String, Long> aliases) {
        Set<String> keys = new HashSet<>();
        for (String raw : addresses) {
            String key = ContactAliases.address(raw);
            if (key == null) return null;
            Long id = aliases.get(key);
            // Shared addresses have id zero. Never reduce the size of a group by
            // merging two members saved under one contact.
            if (id != null && id > 0) key = "contact:" + id;
            if (!keys.add(key)) return null;
        }
        return keys.isEmpty() ? null : keys;
    }

    static void index(Set<Set<String>> index, Chat chat) {
        if (!chat.isIMessage() || chat.isRoutingStub() || chat.getDateDeleted() != null ||
                Boolean.TRUE.equals(chat.isArchived())) return;
        List<String> addresses = chat.getAddresses();
        // The host drops null handle addresses. Never compare a partial roster.
        if (addresses.size() != chat.getHandles().size()) return;
        addresses = RcsChats.displayPeople(chat, addresses);
        Set<String> key = people(addresses);
        if (key != null) {
            index.add(key);
            Set<String> contacts = people(addresses, ContactAliases.snapshot());
            if (contacts != null) index.add(contacts);
        }
    }

    static boolean duplicate(GoogleChat chat, Set<Set<String>> index) {
        if (!chat.isRcs() || index.isEmpty()) return false;
        List<String> addresses = RcsChats.visible(chat, chat.getAddresses());
        Set<String> key = people(addresses);
        if (key == null) return false;
        if (index.contains(key)) return true;
        Set<String> contacts = people(addresses, ContactAliases.snapshot());
        return contacts != null && index.contains(contacts);
    }

    private static BoxStore owner;
    private static DataSubscription chats, handles;
    private static Set<Set<String>> cached;

    static synchronized void invalidate() { cached = null; }

    // CanonicalChatFilter runs once per candidate, including across page boundaries.
    private static synchronized Set<Set<String>> phoneIndex() {
        BoxStore store = Database.INSTANCE.getStore();
        if (owner != store) {
            if (chats != null) chats.cancel();
            if (handles != null) handles.cancel();
            cached = null;
            chats = store.subscribe(Chat.class).onlyChanges().observer(ignored -> invalidate());
            handles = store.subscribe(Handle.class).onlyChanges().observer(ignored -> invalidate());
            owner = store;
        }
        if (cached == null) {
            Set<Set<String>> next = new HashSet<>();
            for (Chat chat : Database.INSTANCE.getChats().getAll()) index(next, chat);
            cached = next;
        }
        return cached;
    }

    public static boolean hidden(StoredChat row) {
        if (row == null) return false;
        if (InboxArchive.contains(row.getGuid())) return true;
        return duplicateRow(row);
    }

    private static boolean duplicateRow(StoredChat row) {
        if (!(row instanceof GoogleChat)) return false;
        GoogleChat chat = (GoogleChat) row;
        try {
            return chat.isRcs() && duplicate(chat, phoneIndex());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    // Keep the host's normal winner selection for all remaining siblings and pins.
    public static List<StoredChat> visible(List<StoredChat> rows) {
        return filter(rows, false);
    }

    // Preserve the host pin list so restoring from the archive needs no database write.
    public static List<StoredChat> pinned(List<StoredChat> rows) {
        return filter(rows, true);
    }

    private static List<StoredChat> filter(List<StoredChat> rows, boolean pins) {
        List<StoredChat> result = null;
        for (int i = 0; i < rows.size(); i++) {
            StoredChat row = rows.get(i);
            if (pins ? duplicateRow(row) : hidden(row)) {
                if (result == null) result = new ArrayList<>(rows.subList(0, i));
            } else if (result != null) result.add(row);
        }
        return result == null ? rows : result;
    }
}
