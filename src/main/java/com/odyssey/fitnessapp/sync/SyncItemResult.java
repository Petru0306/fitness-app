package com.odyssey.fitnessapp.sync;

import java.util.UUID;

/**
 * Outcome of one pushed item.
 * <ul>
 *   <li>{@code APPLIED} — stored (or already identical: re-pushing is idempotent)</li>
 *   <li>{@code STALE} — the server has a newer change (edit or deletion); the client should take
 *       the server's version from the next pull and drop its local change</li>
 *   <li>{@code REJECTED} — invalid or not allowed; retrying it unchanged will fail again, so the
 *       client must not keep it in its outbox</li>
 * </ul>
 */
public record SyncItemResult(String entityType, UUID id, Status status, String message) {

    public enum Status { APPLIED, STALE, REJECTED }

    static SyncItemResult applied(SyncEntityType type, UUID id) {
        return new SyncItemResult(type.toDbValue(), id, Status.APPLIED, null);
    }

    static SyncItemResult stale(SyncEntityType type, UUID id, String message) {
        return new SyncItemResult(type.toDbValue(), id, Status.STALE, message);
    }

    static SyncItemResult rejected(SyncEntityType type, UUID id, String message) {
        return new SyncItemResult(type.toDbValue(), id, Status.REJECTED, message);
    }
}
