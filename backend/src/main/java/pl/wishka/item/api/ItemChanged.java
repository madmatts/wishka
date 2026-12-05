package pl.wishka.item.api;

/**
 * The owner edited an item. Published as a Spring application event inside the edit's transaction; Phase 6 turns
 * significant changes of reserved items into notifications for the reserver (never for the owner, golden rule 1).
 *
 * @param significant name, link, price or description changed (D-20); note, photo and priority edits are silent
 */
public record ItemChanged(long itemId, long ownerId, boolean significant) {}
