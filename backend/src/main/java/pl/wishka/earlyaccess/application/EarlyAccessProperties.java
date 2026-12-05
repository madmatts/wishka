package pl.wishka.earlyaccess.application;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Early access (Phase 3b, D-39 … D-44). Operating procedure: {@code docs/early-access-runbook.md}.
 *
 * @param enabled shows the early-access page and accepts sign-ups (D-39)
 * @param launchDate public opening day; drives retention (D-42), the account flag (D-44) and the invitation guard (D-40)
 * @param zone time zone the launch date is read in
 * @param confirmValidity how long a confirm link works (design: 48 h)
 * @param inviteRatePerMinute launch invitations delivered per minute, to stay within the email provider's limits
 * @param sendInvitations one-off command mode: queue the launch invitations and exit (D-40)
 * @param dryRun with {@code sendInvitations}: only count the addresses, queue nothing
 * @param allowBeforeLaunch with {@code sendInvitations}: allow running before the launch date (tests, rehearsals)
 */
@Validated
@ConfigurationProperties(prefix = "app.early-access")
public record EarlyAccessProperties(
        boolean enabled,
        @NotNull LocalDate launchDate,
        @NotNull ZoneId zone,
        @NotNull Duration confirmValidity,
        @Positive int inviteRatePerMinute,
        boolean sendInvitations,
        boolean dryRun,
        boolean allowBeforeLaunch) {}
