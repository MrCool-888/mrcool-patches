package com.localob.messaging.backend.domain;

/** The host's Outbound type is package-private. Only the RCS patch links this adapter. */
public final class MorpheRcsRoute {
    private MorpheRcsRoute() {}

    public static Chat thread(MergedChat chat) {
        // Replaced at patch time with a read of the existing route, without creating a thread.
        return chat;
    }
}
