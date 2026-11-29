package pl.wishka.item.api;

/**
 * The owner changed an item's status: bought it, received it, deleted it ({@code DELETED} is the soft delete) or
 * restored it. Published inside the transaction; Phase 3 takes archived items off lists, Phase 6 informs reservers.
 */
public record ItemStatusChanged(long itemId, long ownerId, ItemStatus from, ItemStatus to) {}
