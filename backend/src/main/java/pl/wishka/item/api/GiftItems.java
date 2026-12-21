package pl.wishka.item.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Items for people other than the owner: only {@code ACTIVE} ones (D-8), without the private note. It does no access
 * checks: the caller decides who may see a list.
 */
public interface GiftItems {

    /** The active items among {@code itemIds}, in that order. */
    List<GiftItem> findActive(List<Long> itemIds);

    /** Which of {@code itemIds} are active. */
    Set<Long> activeAmong(Collection<Long> itemIds);
}
