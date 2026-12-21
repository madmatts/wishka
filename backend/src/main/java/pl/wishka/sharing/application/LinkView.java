package pl.wishka.sharing.application;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * What a public link shows. The list's owner, when logged in, gets {@link OwnerLinkView}, which has no place for
 * reservation data (golden rule 1); everyone else gets {@link PublicListView}. {@code viewerIsOwner} tells them apart.
 */
public sealed interface LinkView permits OwnerLinkView, PublicListView {

    @JsonProperty("viewerIsOwner")
    boolean viewerIsOwner();
}
