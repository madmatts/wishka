package pl.wishka.item.api;

/** Archive = every status other than {@code ACTIVE} (CLAUDE.md §2). */
public enum ItemStatus {
    ACTIVE,
    BOUGHT_BY_OWNER,
    RECEIVED_AS_GIFT,
    /** Soft delete: still in the owner's archive and restorable. */
    DELETED;

    public boolean isArchived() {
        return this != ACTIVE;
    }
}
