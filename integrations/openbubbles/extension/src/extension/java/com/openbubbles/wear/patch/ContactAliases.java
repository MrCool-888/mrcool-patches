package com.openbubbles.wear.patch;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** One local address-book snapshot, never a lookup per inbox row. */
final class ContactAliases {
    private ContactAliases() {}
    private static final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> pending;
    private static volatile Map<String, Long> current = Collections.emptyMap();

    static String address(String raw) {
        String phone = RcsNumbers.phone(raw);
        if (phone != null) return RcsNumbers.key(phone);
        String normalized = BridgeOps.normalizeAddress(raw);
        if (normalized == null || normalized.contains("@")) return normalized;
        phone = RcsNumbers.phone(normalized);
        return phone == null ? null : RcsNumbers.key(phone);
    }

    static void add(Map<String, Long> map, String raw, long id) {
        String key = address(raw);
        if (key != null && id > 0) map.merge(key, id, (a, b) -> a.equals(b) ? a : 0L);
    }

    static Map<String, Long> snapshot() { return current; }

    static void start(Context context) {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return;
        try {
            context.getContentResolver().registerContentObserver(Data.CONTENT_URI, true,
                    new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override public void onChange(boolean selfChange, Uri uri) { schedule(context, 750); }
                    });
        } catch (RuntimeException unavailable) { /* Still try a single snapshot. */ }
        schedule(context, 0);
    }

    private static synchronized void schedule(Context context, long delay) {
        if (pending != null) pending.cancel(false);
        pending = worker.schedule(() -> {
            Map<String, Long> next = new HashMap<>();
            try (Cursor c = context.getContentResolver().query(Data.CONTENT_URI,
                    new String[]{Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA4},
                    Data.MIMETYPE + " IN (?,?)", new String[]{Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE}, null)) {
                while (c != null && c.moveToNext()) {
                    add(next, c.getString(2), c.getLong(0));
                    if (Phone.CONTENT_ITEM_TYPE.equals(c.getString(1))) add(next, c.getString(3), c.getLong(0));
                }
            } catch (RuntimeException unavailable) { next.clear(); }
            if (!next.equals(current)) {
                current = Collections.unmodifiableMap(next);
                RcsInbox.invalidate();
                InboxArchive.refresh();
            }
        }, delay, TimeUnit.MILLISECONDS);
    }
}
