package pl.wishka.earlyaccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import pl.wishka.common.ratelimit.EmailRateLimiter;
import pl.wishka.earlyaccess.application.EarlyAccessCalendar;
import pl.wishka.earlyaccess.application.EarlyAccessLinks;
import pl.wishka.earlyaccess.application.EarlyAccessProperties;
import pl.wishka.earlyaccess.application.EarlyAccessService;
import pl.wishka.earlyaccess.application.InvitationService;
import pl.wishka.earlyaccess.domain.EarlyAccessSignupRepository;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.Mails;
import pl.wishka.support.TestClient;
import pl.wishka.support.TurnstileTestConfiguration;

class EarlyAccessIT extends AbstractIntegrationTest {

    private static final String SIGN_UP = "/api/public/early-access";

    @Autowired
    InvitationService invitations;

    @Autowired
    EarlyAccessService service;

    @Autowired
    EarlyAccessSignupRepository signups;

    @Autowired
    NotificationPublisher publisher;

    @Autowired
    EmailRateLimiter emailLimiter;

    @Autowired
    EarlyAccessLinks links;

    @Autowired
    TransactionTemplate transactions;

    @Test
    void signUpSendsPolishConfirmationAndTheLinkConfirms() {
        String email = uniqueEmail();

        assertThat(signUp(client(), email, "pl")).hasStatus(HttpStatus.ACCEPTED);

        assertThat(status(email)).isEqualTo("PENDING");
        MimeMessage mail = single(deliverMailTo(email));
        assertThat(Mails.subject(mail)).isEqualTo("Wishka: potwierdź zapis na wczesny dostęp");
        assertThat(Mails.text(mail))
                .contains("Link działa 48 godzin")
                .contains("http://wishka.test/early/confirm?token=");
        assertThat(Mails.html(mail)).contains("Potwierdzam zapis").contains("lang=\"pl\"");

        assertThat(confirm(Mails.token(mail))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(status(email)).isEqualTo("CONFIRMED");
        // Clicking the link again is fine
        assertThat(confirm(Mails.token(mail))).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void englishPageGetsEnglishEmail() {
        String email = uniqueEmail();

        signUp(client().language("en"), email, "en");

        MimeMessage mail = single(deliverMailTo(email));
        assertThat(Mails.subject(mail)).isEqualTo("Wishka: confirm your early-access sign-up");
        assertThat(Mails.text(mail)).contains("valid for 48 hours");
    }

    @Test
    void signingUpAgainWhilePendingSendsANewLinkAndTheOldOneStopsWorking() {
        String email = uniqueEmail();
        signUp(client(), email, "pl");
        String firstToken = Mails.token(single(deliverMailTo(email)));

        assertThat(signUp(client(), email.toUpperCase(), "pl")).hasStatus(HttpStatus.ACCEPTED);

        List<MimeMessage> mails = deliverMailTo(email);
        assertThat(mails).hasSize(2);
        assertThat(confirm(firstToken)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(confirm(Mails.token(mails.get(1)))).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void confirmedAddressLooksTheSameButGetsNoNewEmail() {
        String email = uniqueEmail();
        signUp(client(), email, "pl");
        confirm(Mails.token(single(deliverMailTo(email))));

        assertThat(signUp(client(), email, "pl")).hasStatus(HttpStatus.ACCEPTED);

        assertThat(deliverMailTo(email)).hasSize(1);
        assertThat(status(email)).isEqualTo("CONFIRMED");
    }

    @Test
    void perEmailLimitStopsEmailsButNotTheAnswer() {
        String email = uniqueEmail();

        for (int i = 0; i < 4; i++) {
            assertThat(signUp(client(), email, "pl")).hasStatus(HttpStatus.ACCEPTED);
        }

        assertThat(deliverMailTo(email)).hasSize(3);
    }

    @Test
    void consentIsRequired() {
        String email = uniqueEmail();

        assertThat(client().post(SIGN_UP, """
                        {"email":"%s","consent":false,"locale":"pl","turnstileToken":"ok"}""".formatted(email)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("VALIDATION_FAILED"));
        assertThat(signups.findByEmail(email)).isEmpty();
    }

    @Test
    void failedTurnstileIsRejected() {
        String email = uniqueEmail();

        assertThat(client().post(SIGN_UP, """
                        {"email":"%s","consent":true,"locale":"pl","turnstileToken":"%s"}""".formatted(email, TurnstileTestConfiguration.FAILING_TOKEN)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("CAPTCHA_FAILED"));
        assertThat(signups.findByEmail(email)).isEmpty();
    }

    @Test
    void expiredLinkIsRejectedAndTheAddressIsDeleted() {
        String email = uniqueEmail();
        signUp(client(), email, "pl");
        String token = Mails.token(single(deliverMailTo(email)));
        jdbc.update(
                "update early_access_signups set confirm_expires_at = now() - interval '1 minute' where email = ?",
                email);

        assertThat(confirm(token))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("TOKEN_INVALID_OR_EXPIRED"));

        service.deleteExpiredPending();
        assertThat(signups.findByEmail(email)).isEmpty();
    }

    @Test
    void unknownConfirmTokenIsRejected() {
        assertThat(confirm("made-up"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("TOKEN_INVALID_OR_EXPIRED"));
    }

    @Test
    void configTellsThePageWhatItNeeds() {
        assertThat(client().get(SIGN_UP + "/config"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.enabled", e -> assertThat(e).isEqualTo(true))
                .hasPathSatisfying("$.contactEmail", c -> assertThat(c).isEqualTo("kontakt@wishka.pl"));
    }

    @Test
    void invitationsAreNotSentBeforeTheLaunchDate() {
        // The test launch date is 2099-12-31
        assertThatThrownBy(() -> invitations.queueInvitations(false, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2099-12-31");
    }

    @Test
    void invitationRunSendsOneEmailPerConfirmedAddressWithOneClickUnsubscribe() throws MessagingException {
        String email = confirmedSignUp("en");

        InvitationService.InvitationRun dryRun = invitations.queueInvitations(true, true);
        assertThat(dryRun.confirmed()).isPositive();
        assertThat(dryRun.queued()).isZero();
        assertThat(status(email)).isEqualTo("CONFIRMED");

        InvitationService.InvitationRun run = invitations.queueInvitations(false, true);
        assertThat(run.queued()).isPositive();
        assertThat(status(email)).isEqualTo("INVITED");
        assertThat(invitations.queueInvitations(false, true).queued()).isZero();

        List<MimeMessage> mails = deliverMailTo(email);
        assertThat(mails).hasSize(2); // confirmation + invitation
        MimeMessage invitation = mails.get(1);
        assertThat(Mails.subject(invitation)).isEqualTo("Wishka is live — come on in!");
        assertThat(Mails.text(invitation))
                .contains("http://wishka.test/register?src=early")
                .contains("http://wishka.test/early/unsubscribe?token=");
        assertThat(invitation.getHeader("List-Unsubscribe")[0])
                .startsWith("<http://wishka.test/api/public/early-access/unsubscribe/one-click?token=");
        assertThat(invitation.getHeader("List-Unsubscribe-Post")[0]).isEqualTo("List-Unsubscribe=One-Click");
        // The one-time links are wiped from the outbox once delivered
        assertThat(jdbc.queryForObject(
                        "select payload::text from outbox_events where type = 'EARLY_ACCESS_INVITATION' "
                                + "and recipient_email = ?",
                        String.class,
                        email))
                .isEqualTo("{}");
    }

    @Test
    void unsubscribeDeletesTheAddressAndCanBeRepeated() {
        String email = confirmedSignUp("pl");
        invitations.queueInvitations(false, true);
        String unsubscribeToken = Mails.token(deliverMailTo(email).get(1));

        assertThat(client().post(SIGN_UP + "/unsubscribe", "{\"token\":\"%s\"}".formatted(unsubscribeToken)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(signups.findByEmail(email)).isEmpty();

        assertThat(client().post(SIGN_UP + "/unsubscribe", "{\"token\":\"%s\"}".formatted(unsubscribeToken)))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void mailClientsCanUnsubscribeWithOneClickWithoutCsrf() {
        String email = confirmedSignUp("pl");
        invitations.queueInvitations(false, true);
        String unsubscribeToken = Mails.token(deliverMailTo(email).get(1));

        // Exactly what a mail client does with the List-Unsubscribe header: POST to its URL, no cookies, no CSRF
        assertThat(mvc.post()
                        .uri(SIGN_UP + "/unsubscribe/one-click?token=" + unsubscribeToken)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("List-Unsubscribe=One-Click"))
                .hasStatus(HttpStatus.OK);
        assertThat(signups.findByEmail(email)).isEmpty();
    }

    @Test
    void afterTheLaunchDateAddressesAreDeletedExceptUninvitedConfirmedOnes() {
        String pending = uniqueEmail();
        signUp(client(), pending, "pl");
        String invited = confirmedSignUp("pl");
        invitations.queueInvitations(false, true);
        String waiting = confirmedSignUp("pl");

        Integer deletedOnLaunchDay = transactions.execute(
                status -> serviceAt(Instant.parse("2099-12-31T22:00:00Z")).purgeAfterLaunch());
        assertThat(deletedOnLaunchDay)
                .as("on the launch date itself (23:00 in Warsaw) nothing is deleted")
                .isZero();

        transactions.executeWithoutResult(
                status -> serviceAt(Instant.parse("2100-01-01T00:00:00Z")).purgeAfterLaunch());

        assertThat(signups.findByEmail(pending)).isEmpty();
        assertThat(signups.findByEmail(invited)).isEmpty();
        assertThat(status(waiting)).isEqualTo("CONFIRMED");
    }

    @Test
    void accountsCreatedBeforeTheEndOfTheLaunchDateAreEarlyAccess() {
        TestClient browser = client().registered(uniqueEmail(), "kot-w-butach-27");

        assertThat(browser.get("/api/me"))
                .bodyJson()
                .hasPathSatisfying("$.earlyAccess", flag -> assertThat(flag).isEqualTo(true));
    }

    private String confirmedSignUp(String language) {
        String email = uniqueEmail();
        signUp(client().language(language), email, language);
        confirm(Mails.token(single(deliverMailTo(email))));
        return email;
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult signUp(
            TestClient browser, String email, String locale) {
        return browser.post(SIGN_UP, """
                {"email":"%s","consent":true,"locale":"%s","turnstileToken":"ok"}""".formatted(email, locale));
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult confirm(String token) {
        return client().post(SIGN_UP + "/confirm", "{\"token\":\"%s\"}".formatted(token));
    }

    private String status(String email) {
        return jdbc.queryForObject("select status from early_access_signups where email = ?", String.class, email);
    }

    private static MimeMessage single(List<MimeMessage> mails) {
        assertThat(mails).hasSize(1);
        return mails.getFirst();
    }

    /** The service as it behaves at {@code now}, with the test launch date 2099-12-31. */
    private EarlyAccessService serviceAt(Instant now) {
        EarlyAccessProperties properties = new EarlyAccessProperties(
                true,
                LocalDate.of(2099, 12, 31),
                ZoneId.of("Europe/Warsaw"),
                Duration.ofHours(48),
                60,
                false,
                false,
                false);
        return new EarlyAccessService(
                signups,
                publisher,
                emailLimiter,
                links,
                new EarlyAccessCalendar(properties),
                properties,
                Clock.fixed(now, ZoneOffset.UTC));
    }
}
