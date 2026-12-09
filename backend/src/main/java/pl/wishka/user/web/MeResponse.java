package pl.wishka.user.web;

import java.util.List;
import pl.wishka.user.api.LinkedLogin;
import pl.wishka.user.api.UserAccount;

/**
 * The logged-in user's profile.
 *
 * @param linkedLogins external logins, e.g. Google with the Google account's email
 * @param hasPassword whether a password is set (a Google-only user has none)
 * @param earlyAccess account created during the early-access period (D-44); no UI yet
 */
public record MeResponse(
        long id,
        String email,
        String displayName,
        String locale,
        boolean emailVerified,
        boolean hasPassword,
        List<LinkedLogin> linkedLogins,
        boolean earlyAccess) {

    static MeResponse from(UserAccount account) {
        return new MeResponse(
                account.id(),
                account.email(),
                account.displayName(),
                account.locale().getLanguage(),
                account.emailVerified(),
                account.hasPassword(),
                account.linkedLogins(),
                account.earlyAccess());
    }
}
