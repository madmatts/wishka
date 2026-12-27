package pl.wishka.user.api;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The user module's API for other modules (auth, notifications). Other modules never touch the user tables directly.
 */
public interface UserAccounts {

    Optional<UserAccount> findById(long userId);

    /** The accounts that exist among {@code userIds}, in no particular order. */
    List<UserAccount> findAllById(Collection<Long> userIds);

    Optional<UserAccount> findByEmail(String email);

    Optional<UserAccount> findByProvider(AuthProvider provider, String subject);

    /** Creates a user. Throws {@code EMAIL_TAKEN} if the email is already registered. */
    UserAccount create(NewUser newUser);

    void changePassword(long userId, String passwordHash);

    /** Removes the password. Throws {@code LAST_LOGIN_METHOD} if it is the only way to log in. */
    void removePassword(long userId);

    /** Confirms the email; on the actual transition publishes {@link EmailVerified} in the same transaction. */
    void markEmailVerified(long userId);

    /** Links an external login. Throws {@code PROVIDER_ALREADY_LINKED} if it belongs to another user. */
    UserAccount linkProvider(long userId, AuthProvider provider, String subject, String providerEmail);

    /** Unlinks an external login. Throws {@code LAST_LOGIN_METHOD} if it is the only way to log in. */
    void unlinkProvider(long userId, AuthProvider provider);

    /** Deletes the account and all it owns, after publishing {@link AccountDeleting} in the same transaction. */
    void delete(long userId);

    /** Accounts that were deleted once and exist again, because an older backup was restored. */
    List<Long> findRestoredAfterDeletion();

    UserAccount updateProfile(long userId, @Nullable String displayName, @Nullable Locale locale);
}
