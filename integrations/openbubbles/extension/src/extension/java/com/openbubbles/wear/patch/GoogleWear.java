package com.openbubbles.wear.patch;

import android.util.Log;
import com.localob.messaging.backend.db.Database;
import com.localob.messaging.backend.db.GoogleChat;
import com.localob.messaging.backend.db.GoogleChat_;
import com.localob.messaging.backend.db.GoogleMessage;
import com.localob.messaging.backend.db.GoogleMessage_;
import com.localob.messaging.backend.rust.GmTransport;
import io.objectbox.query.Query;
import io.objectbox.query.QueryBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Build 309 stores its linked RCS/SMS conversations separately from iMessage. */
final class GoogleWear {
    private static final Pattern GUID = Pattern.compile("gmessages-chat-[A-Za-z0-9_-]{1,512}");

    private GoogleWear() {}

    static boolean isGuid(String guid) {
        return guid != null && GUID.matcher(guid).matches();
    }

    static GoogleChat resolve(String guid) {
        try (Query<GoogleChat> query = Database.INSTANCE.getGoogleChats().query()
                .equal(GoogleChat_.guid, guid, QueryBuilder.StringOrder.CASE_SENSITIVE).build()) {
            GoogleChat chat = query.findUnique();
            if (chat == null || chat.isGone() || chat.getDateDeleted() != null) return null;
            // Use the host's registered object for send and markRead, never reconstruct
            // a conversation from the displayed (self-filtered) phone numbers.
            GoogleChat registered = chat.registered();
            return guid.equals(registered.getGuid()) && registered.getId() == chat.getId()
                    ? registered : null;
        }
    }

    static boolean addChats(List<JSONObject> directory, Set<Set<String>> iMessage, JSONArray hidden) {
        // Build 309 marks conversations absent from the linked inbox as gone.
        // Include their IDs in the first page so existing caches can hide them too.
        try {
            for (GoogleChat chat : Database.INSTANCE.getGoogleChats().getAll()) {
                if (!isGuid(chat.getGuid())) continue;
                try {
                    if (InboxArchive.contains(chat.getGuid()) || chat.isGone() || chat.getDateDeleted() != null || RcsInbox.duplicate(chat, iMessage)) {
                        hidden.put(chat.getGuid());
                    } else if (chat.getLastMessageDate() != null) {
                        directory.add(summary(chat));
                    }
                } catch (Exception e) { Log.w("OBWearPatch", "Skipped unreadable linked chat", e); }
            }
            return true;
        } catch (RuntimeException e) {
            Log.w("OBWearPatch", "Linked conversations unavailable", e);
            return false;
        }
    }

    private static JSONObject summary(GoogleChat chat) throws Exception {
        List<String> people = RcsChats.visible(chat, chat.getAddresses());
        boolean group = people.size() > 1;
        JSONArray members = new JSONArray();
        for (String person : people) {
            if (members.length() == 32) break;
            if (person != null && !person.isBlank()) members.put(BridgeOps.bounded(person, 254));
        }
        String title = !group && chat.getAddresses().size() > people.size() ? "" : chat.getDisplayName();
        JSONObject out = new JSONObject().put("id", chat.getGuid()).put("isGroup", group)
                .put("participants", members).put("unread", chat.getHasUnreadMessage())
                .put("transport", chat.isRcs() ? "RCS" : group ? "MMS" : "SMS")
                .put("title", BridgeOps.bounded(title, 160))
                .put("lastTimestamp", time(chat.getLastMessageDate()));
        if (!group && people.size() == 1) out.put("address", BridgeOps.normalizeAddress(people.get(0)));
        return out;
    }

    // Only load previews and artwork for the requested page.
    static void enrich(JSONObject out) throws Exception {
        GoogleChat chat = resolve(out.getString("id"));
        if (chat == null) return;
        List<GoogleMessage> latest = rows(chat, 1);
        out.put("lastPreview", latest.isEmpty() ? "" : preview(latest.get(0)));
        BridgeOps.putGroupAvatarMembers(out, chat);
    }

    private static List<GoogleMessage> rows(GoogleChat chat, int limit) {
        try (Query<GoogleMessage> query = Database.INSTANCE.getGoogleMessages()
                .query(GoogleChat.Companion.shownIn$local_ob_backend_release(chat.getId()))
                .orderDesc(GoogleMessage_.dateCreated).orderDesc(GoogleMessage_.guid).build()) {
            return query.find(0, limit);
        }
    }

    static JSONObject thread(String guid, int limit, ChatNames names) throws Exception {
        GoogleChat chat = resolve(guid);
        if (chat == null) throw new IllegalStateException("Conversation not found.");
        JSONObject out = summary(chat);
        names.apply(out);
        BridgeOps.putGroupAvatarMembers(out, chat);
        List<GoogleMessage> found = rows(chat, limit);
        out.put("lastPreview", found.isEmpty() ? "" : preview(found.get(0)));
        List<JSONObject> messages = new ArrayList<>();
        int chars = 0;
        for (GoogleMessage row : found) {
            JSONObject item = message(row, names);
            if (item == null) continue;
            chars += item.toString().length() + 1;
            if (chars > BridgeOps.MAX_COLLECTION_CHARS) break;
            messages.add(item);
        }
        Collections.reverse(messages);
        return out.put("messages", new JSONArray(messages));
    }

    private static long time(Date date) { return date == null ? 0L : date.getTime(); }

    private static String preview(GoogleMessage row) {
        if (row.getDateUnsent() != null) return "Message unsent";
        String text = BridgeOps.bounded(row.getText(), BridgeOps.MAX_TEXT_LENGTH);
        return text.isBlank() && row.getHasAttachments() ? "Attachment" : text;
    }

    static JSONObject message(GoogleMessage row, ChatNames names) throws Exception {
        String id = row.getGuid();
        if (row.getDateDeleted() != null || id == null || id.isBlank() || id.length() > 512) return null;
        boolean unsent = row.getDateUnsent() != null;
        boolean mine = Boolean.TRUE.equals(row.isFromMe());
        String text = preview(row);
        if (text.isBlank()) return null;
        JSONObject out = new JSONObject().put("id", id).put("unsent", unsent)
                .put("text", text).put("fromMe", mine).put("timestamp", time(row.getDateCreated()));
        GmTransport transport = row.getTransport$local_ob_backend_release();
        if (transport != null) out.put("transport", transport.name());
        String sender = row.getSender();
        if (!mine && sender != null)
            out.put("sender", BridgeOps.bounded(names == null ? sender : names.sender(sender), 254));
        if (mine && row.getState() != null) out.put("status", row.getState().toLowerCase(Locale.ROOT));
        if (!unsent && row.getDateEdited() != null) out.put("editedAt", time(row.getDateEdited()));
        if (!unsent && row.getHasAttachments()) {
            out.put("attachment", true);
            CompanionMediaProvider.putMedia(out, row);
        }
        return out;
    }
}
