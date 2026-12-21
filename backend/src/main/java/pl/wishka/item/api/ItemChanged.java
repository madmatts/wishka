package pl.wishka.item.api;

/**
 * The owner edited an item. Published as a Spring application event inside the edit's transaction, after the change was
 * written. Listeners must never tell the owner anything (golden rule 1).
 *
 * @param significant name, link, price or a substantial part of the description changed (D-20); note, photo and
 *     priority edits are silent
 */
public record ItemChanged(ItemSnapshot before, ItemSnapshot after, boolean significant) {}
