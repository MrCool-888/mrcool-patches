package com.openbubbles.wear.patch;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.MutableState;
import androidx.compose.runtime.SnapshotStateKt;
import androidx.compose.ui.platform.AndroidCompositionLocals_androidKt;
import androidx.paging.PagingSource;
import com.localob.messaging.app.settings.SettingRowsKt;
import com.localob.messaging.backend.domain.Chat;
import com.localob.messaging.backend.domain.MergedChat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import kotlin.Unit;
import org.json.JSONArray;

/** A reversible local inbox filter. No remote mutation or change to routing. */
public final class InboxArchive {
    private static final Set<PagingSource<?, ?>> pages =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final MutableState<Set<String>> archived =
            SnapshotStateKt.mutableStateOf(Collections.emptySet(), SnapshotStateKt.structuralEqualityPolicy());
    private static final String FILE = "ob_local_archive";
    private InboxArchive() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static void load(Context context) {
        Set<String> ids = new HashSet<>();
        for (String key : prefs(context).getAll().keySet()) {
            try {
                JSONArray group = new JSONArray(key);
                for (int i = 0; i < group.length(); i++) ids.add(group.getString(i));
            } catch (org.json.JSONException ignored) { }
        }
        archived.setValue(ids);
    }

    public static void track(PagingSource<?, ?> source) {
        synchronized (pages) { pages.add(source); }
    }

    static void refresh() {
        List<PagingSource<?, ?>> current;
        synchronized (pages) { current = new ArrayList<>(pages); }
        for (PagingSource<?, ?> page : current) page.invalidate();
        EmbeddedHooks.inboxChanged();
    }

    static boolean contains(String guid) { return archived.getValue().contains(guid); }

    private static List<String> ids(Chat chat) {
        List<String> ids = chat instanceof MergedChat
                ? new ArrayList<>(((MergedChat) chat).getGuids())
                : new ArrayList<>(Collections.singletonList(chat.getGuid()));
        ids.removeIf(id -> id == null || id.isBlank());
        Collections.sort(ids);
        return ids;
    }

    public static List<Chat> pins(List<Chat> rows) {
        Set<String> hidden = archived.getValue();
        if (hidden.isEmpty()) return rows;
        List<Chat> result = new ArrayList<>();
        for (Chat row : rows) if (Collections.disjoint(ids(row), hidden)) result.add(row);
        return result;
    }

    static void change(Context context, List<String> ids, String label) {
        if (ids.isEmpty()) return;
        SharedPreferences.Editor editor = prefs(context).edit();
        if (label != null) editor.putString(new JSONArray(ids).toString(), label);
        else {
            for (String key : prefs(context).getAll().keySet()) {
                try {
                    JSONArray group = new JSONArray(key);
                    for (int i = 0; i < group.length(); i++) {
                        if (ids.contains(group.getString(i))) { editor.remove(key); break; }
                    }
                } catch (org.json.JSONException ignored) { }
            }
        }
        editor.apply();
        load(context);
        refresh();
    }

    public static void settingRow(Chat chat, Composer composer) {
        Context context = (Context) composer.consume(AndroidCompositionLocals_androidKt.getLocalContext());
        List<String> ids = ids(chat);
        if (ids.isEmpty()) return;
        // The containing settings section is skippable. Subscribe the action
        // itself so its label and callback change immediately after a tap.
        composer = composer.startRestartGroup(0x4f424152);
        boolean hidden = !Collections.disjoint(ids, archived.getValue());
        SettingRowsKt.SettingLink(hidden ? "Unarchive chat" : "Archive chat",
                hidden ? "Return this conversation to the inbox" : "Hide on OpenBubbles and Wear OS. Restore in Morphe patches.",
                null, () -> {
                    String title = chat.getDisplayNameFlow().getValue();
                    if (title == null || title.isBlank()) title = String.join(", ", RcsChats.participants(chat).getValue());
                    if (title.isBlank()) title = "Conversation";
                    change(context, ids, hidden ? null : title);
                    Toast.makeText(context, hidden ? "Chat restored" : "Chat archived", Toast.LENGTH_SHORT).show();
                    return Unit.INSTANCE;
                }, composer, 1, 4);
        androidx.compose.runtime.ScopeUpdateScope scope = composer.endRestartGroup();
        if (scope != null) scope.updateScope((next, flags) -> {
            settingRow(chat, next);
            return Unit.INSTANCE;
        });
    }

    static void manage(Context context) {
        SharedPreferences prefs = prefs(context);
        List<String> keys = new ArrayList<>(prefs.getAll().keySet());
        keys.sort((a, b) -> prefs.getString(a, "").compareToIgnoreCase(prefs.getString(b, "")));
        String[] titles = new String[keys.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = prefs.getString(keys.get(i), "Conversation");
        AlertDialog.Builder dialog = new AlertDialog.Builder(context).setTitle("Archived chats")
                .setNegativeButton("Close", null);
        if (titles.length == 0) dialog.setMessage("Archive a chat from its conversation settings.");
        else dialog.setItems(titles, (d, i) -> new AlertDialog.Builder(context)
                .setTitle("Restore chat?").setMessage(titles[i])
                .setNegativeButton("Cancel", null).setPositiveButton("Restore", (confirm, which) -> {
                    prefs.edit().remove(keys.get(i)).apply();
                    load(context);
                    refresh();
                    Toast.makeText(context, "Chat restored", Toast.LENGTH_SHORT).show();
                }).show());
        dialog.show();
    }
}
