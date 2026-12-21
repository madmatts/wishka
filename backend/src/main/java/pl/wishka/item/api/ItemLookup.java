package pl.wishka.item.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/** Items in any status, for modules that act on them. It does no access checks: the caller does. */
public interface ItemLookup {

    /**
     * The item if it's active, protected from the owner's edits until the caller's transaction ends. It only locks the
     * row and never writes to it, so the owner can't notice (golden rule 1).
     */
    Optional<ItemSnapshot> lockActive(long itemId);

    /** The items that exist among {@code itemIds}, in no particular order. */
    List<ItemSnapshot> findAllById(Collection<Long> itemIds);

    OptionalLong ownerOf(long itemId);
}
