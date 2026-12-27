package pl.wishka.user.api;

import java.util.Set;

/**
 * An account is about to be deleted. Published synchronously, in the deleting transaction, while the account and
 * everything it owns still exist. What belongs to the account by a foreign key goes by itself; listeners take care of
 * the rest: what other people have about this person (D-47), files, and people who have to be told (D-25).
 *
 * @param addresses every email address of the account, in lower case: its own and those of linked logins
 */
public record AccountDeleting(long userId, Set<String> addresses) {

    public AccountDeleting {
        addresses = Set.copyOf(addresses);
    }
}
