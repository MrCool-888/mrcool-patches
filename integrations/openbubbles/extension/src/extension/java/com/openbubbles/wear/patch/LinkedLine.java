package com.openbubbles.wear.patch;

import com.localob.messaging.backend.db.Database;
import com.localob.messaging.backend.db.GoogleChat;
import io.objectbox.BoxStore;
import io.objectbox.reactive.DataSubscription;
import java.util.List;

/** Imported conversations can be missing their own isMe marker. Only trust an
 * unambiguous line explicitly identified by the linked account in other chats. */
final class LinkedLine {
    private static BoxStore owner;
    private static DataSubscription changes;
    private static boolean loaded;
    private static String number;
    private LinkedLine() {}

    private static void invalidate() {
        synchronized (LinkedLine.class) { loaded = false; }
        // The iMessage roster index also uses the linked line. Do not acquire
        // the inbox lock while holding the line lock.
        RcsInbox.invalidate();
        ImportedPairs.schedule();
    }

    static synchronized String confirmed() {
        try {
            BoxStore store = Database.INSTANCE.getStore();
            if (owner != store) {
                if (changes != null) changes.cancel();
                changes = store.subscribe(GoogleChat.class).onlyChanges().observer(ignored -> invalidate());
                owner = store;
                ImportedPairs.schedule();
                loaded = false;
            }
            if (!loaded) {
                number = find(Database.INSTANCE.getGoogleChats().getAll());
                loaded = true;
            }
            return number;
        } catch (RuntimeException unavailable) { return null; }
    }

    static String find(List<GoogleChat> chats) {
        String found = null;
        for (GoogleChat chat : chats) {
            if (chat.isGone() || chat.getDateDeleted() != null) continue;
            for (GoogleChat.Member member : chat.getMembers$local_ob_backend_release()) {
                if (!member.isMe()) continue;
                String candidate = RcsNumbers.phone(member.getAddress());
                if (candidate == null) continue;
                if (found != null && !RcsNumbers.key(found).equals(RcsNumbers.key(candidate))) return null;
                found = candidate;
            }
        }
        return found;
    }
}
