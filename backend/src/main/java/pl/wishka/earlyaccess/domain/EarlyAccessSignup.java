package pl.wishka.earlyaccess.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** One address on the early-access list. Tokens are stored only as SHA-256 hashes (D-12); no name, no IP. */
@Entity
@Table(name = "early_access_signups")
public class EarlyAccessSignup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "citext")
    private String email;

    @Column(nullable = false, length = 2)
    private String locale;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SignupStatus status;

    @Column(name = "confirm_token_hash", nullable = false, length = 64)
    private String confirmTokenHash;

    @Column(name = "confirm_expires_at", nullable = false)
    private Instant confirmExpiresAt;

    @Column(name = "unsubscribe_token_hash", length = 64)
    private @Nullable String unsubscribeTokenHash;

    @Column(name = "consent_at", nullable = false)
    private Instant consentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private @Nullable Instant confirmedAt;

    @Column(name = "invited_at")
    private @Nullable Instant invitedAt;

    protected EarlyAccessSignup() {}

    /** A new sign-up: the consent checkbox was ticked at {@code now}, the confirm link works until {@code expiresAt}. */
    public EarlyAccessSignup(String email, Locale locale, String confirmTokenHash, Instant now, Instant expiresAt) {
        this.email = email;
        this.locale = locale.getLanguage();
        this.status = SignupStatus.PENDING;
        this.confirmTokenHash = confirmTokenHash;
        this.confirmExpiresAt = expiresAt;
        this.consentAt = now;
        this.createdAt = now;
    }

    /** The same address signed up again before confirming: new link (the old one stops working), fresh consent. */
    public void renewConfirmation(String newConfirmTokenHash, Locale newLocale, Instant now, Instant expiresAt) {
        this.confirmTokenHash = newConfirmTokenHash;
        this.confirmExpiresAt = expiresAt;
        this.locale = newLocale.getLanguage();
        this.consentAt = now;
    }

    /**
     * Confirms the sign-up. Clicking the link again after confirming is fine (idempotent); an expired pending link
     * isn't.
     *
     * @return {@code false} when the link has expired
     */
    public boolean confirm(Instant now) {
        if (status != SignupStatus.PENDING) {
            return true;
        }
        if (!now.isBefore(confirmExpiresAt)) {
            return false;
        }
        this.status = SignupStatus.CONFIRMED;
        this.confirmedAt = now;
        return true;
    }

    /** The launch invitation has been queued; {@code unsubscribeTokenHash} belongs to the link in that email. */
    public void markInvited(String unsubscribeTokenHash, Instant now) {
        this.status = SignupStatus.INVITED;
        this.unsubscribeTokenHash = unsubscribeTokenHash;
        this.invitedAt = now;
    }

    public Long id() {
        return id;
    }

    public String email() {
        return email;
    }

    public Locale locale() {
        return Locale.of(locale);
    }

    public SignupStatus status() {
        return status;
    }
}
