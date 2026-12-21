package pl.wishka.item.api;

/**
 * The owner changed an item's status: bought it, received it, deleted it ({@code DELETED} is the soft delete) or
 * restored it. Published inside the transaction, after the change was written. Lists keep archived items but hide them (restoring brings them back
 * in place). Listeners must never tell the owner anything (golden rule 1).
 */
public record ItemStatusChanged(long itemId, long ownerId, ItemStatus from, ItemStatus to) {}
