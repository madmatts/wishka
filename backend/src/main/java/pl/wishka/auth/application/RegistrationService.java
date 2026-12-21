package pl.wishka.auth.application;

import java.time.Clock;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.earlyaccess.api.EarlyAccessPeriod;
import pl.wishka.user.api.NewUser;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

@Service
public class RegistrationService {

    private final UserAccounts userAccounts;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService verification;
    private final EarlyAccessPeriod earlyAccessPeriod;
    private final Clock clock;

    public RegistrationService(
            UserAccounts userAccounts,
            PasswordEncoder passwordEncoder,
            EmailVerificationService verification,
            EarlyAccessPeriod earlyAccessPeriod,
            Clock clock) {
        this.userAccounts = userAccounts;
        this.passwordEncoder = passwordEncoder;
        this.verification = verification;
        this.earlyAccessPeriod = earlyAccessPeriod;
        this.clock = clock;
    }

    /**
     * Creates the account and queues the verification email; both commit together or not at all.
     *
     * @param returnPath frontend path the verification link returns to (an invitation page or a public list), or {@code null}
     */
    @Transactional
    public UserAccount register(
            String email, String password, String displayName, Locale locale, @Nullable String returnPath) {
        UserAccount account = userAccounts.create(new NewUser(
                email,
                displayName,
                passwordEncoder.encode(password),
                locale,
                false,
                true,
                earlyAccessPeriod.includes(clock.instant())));
        verification.sendVerification(account, returnPath);
        return account;
    }
}
