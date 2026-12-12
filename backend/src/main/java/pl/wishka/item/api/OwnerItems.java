package pl.wishka.item.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The item module's API for other modules (wishlists, later sharing). Every lookup is scoped to the owner: another
 * user's item simply isn't returned.
 */
public interface OwnerItems {

    /** The owner's items among {@code itemIds}, in any status. Ids that aren't the owner's items are left out. */
    List<OwnerItemResponse> findOwned(long ownerId, Collection<Long> itemIds);

    /** Ids of the owner's {@code ACTIVE} items. */
    Set<Long> activeItemIds(long ownerId);
}
