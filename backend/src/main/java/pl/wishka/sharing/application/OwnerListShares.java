package pl.wishka.sharing.application;

import java.util.List;

/** All of the owner's circles, each with whether it sees the list: the switches in the "Share list" panel. */
public record OwnerListShares(List<OwnerCircleShare> circles) {

    public record OwnerCircleShare(long id, String name, int memberCount, boolean shared) {}
}
