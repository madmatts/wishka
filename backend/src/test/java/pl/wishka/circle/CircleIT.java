package pl.wishka.circle;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.circle.application.CircleInvitationService;
import pl.wishka.circle.application.CircleService;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.Mails;
import pl.wishka.support.TestClient;
import pl.wishka.user.api.UserAccounts;

class CircleIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "kot-w-butach-27";
    private static final Pattern INVITE_LINK = Pattern.compile("/invite/([A-Za-z0-9_-]+)");

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleInvitationService invitationService;

    @Autowired
    private UserAccounts userAccounts;

    // --- owner: circles and the limit -------------------------------------------------------------------------------

    @Test
    void ownerCreatesRenamesAndDeletesCircles() {
        Person owner = verified("Ania");

        MvcTestResult created = owner.client.post("/api/me/circles", "{\"name\":\"  Rodzina  \"}");
        assertThat(created)
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Rodzina"))
                .hasPathSatisfying("$.members.length()", v -> assertThat(v).isEqualTo(0))
                .hasPathSatisfying("$.invitations.length()", v -> assertThat(v).isEqualTo(0));
        long id = idOf(created);

        assertThat(owner.client.put("/api/me/circles/" + id, "{\"name\":\"Najbliżsi\"}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Najbliżsi"));
        assertThat(owner.client.get("/api/me/circles"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.max", v -> assertThat(v).isEqualTo(5))
                .hasPathSatisfying("$.circles[0].name", v -> assertThat(v).isEqualTo("Najbliżsi"))
                .hasPathSatisfying(
                        "$.circles[0].memberCount", v -> assertThat(v).isEqualTo(0));

        assertThat(owner.client.delete("/api/me/circles/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(owner.client.get("/api/me/circles/" + id))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("CIRCLE_NOT_FOUND"));
    }

    @Test
    void invalidNamesAreRejected() {
        Person owner = verified("Ania");
        assertThat(owner.client.post("/api/me/circles", "{\"name\":\"   \"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("VALIDATION_FAILED"));
        assertThat(owner.client.post("/api/me/circles", "{\"name\":\"%s\"}".formatted("x".repeat(61))))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(client().get("/api/me/circles")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void theSixthCircleIsRejectedWithATranslatedError() {
        Person owner = verified("Ania");
        for (int i = 1; i <= 5; i++) {
            circle(owner, "Krąg " + i);
        }

        assertThat(owner.client.post("/api/me/circles", "{\"name\":\"Szósty\"}"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("CIRCLE_LIMIT_REACHED"))
                .hasPathSatisfying("$.params.max", v -> assertThat(v).isEqualTo(5))
                .hasPathSatisfying("$.detail", d -> assertThat(d).asString().contains("5 kręgów"));
    }

    @Test
    void parallelRequestsCannotCreateASixthCircle() throws Exception {
        Person owner = verified("Ania");
        for (int i = 1; i <= 4; i++) {
            circle(owner, "Krąg " + i);
        }
        long ownerId = userId(owner.email);

        List<Callable<Boolean>> attempts = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String name = "Wyścig " + i;
            attempts.add(() -> {
                try {
                    circleService.create(ownerId, name);
                    return true;
                } catch (ApiException e) {
                    assertThat(e.code()).isEqualTo(ErrorCode.CIRCLE_LIMIT_REACHED);
                    return false;
                }
            });
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        int created = 0;
        try {
            for (Future<Boolean> result : pool.invokeAll(attempts)) {
                created += result.get() ? 1 : 0;
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(created).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from circles where owner_id = ?", Integer.class, ownerId))
                .isEqualTo(5);
    }

    // --- invitations ------------------------------------------------------------------------------------------------

    @Test
    void anExistingUserAcceptsAndTheOwnerIsNotified() {
        Person owner = verified("Ania");
        Person guest = verified("Tadeusz", "en");
        long circle = circle(owner, "Rodzina");

        assertThat(owner.client.post(invitations(circle), emails(guest.email)))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.invitations[0].email", v -> assertThat(v).isEqualTo(guest.email))
                .hasPathSatisfying("$.invitations[0].status", v -> assertThat(v).isEqualTo("PENDING"));

        MimeMessage invite = single(deliverMailTo(guest.email));
        assertThat(Mails.subject(invite)).isEqualTo("Ania invites you to the “Rodzina” circle");
        assertThat(Mails.text(invite)).contains("valid until").contains("/invite/");
        String token = inviteToken(invite);

        assertThat(client().get("/api/public/invitations/" + token))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.circleName", v -> assertThat(v).isEqualTo("Rodzina"))
                .hasPathSatisfying("$.inviterName", v -> assertThat(v).isEqualTo("Ania"))
                // D-45: without a session only a masked hint, never the address
                .hasPathSatisfying("$.invitedEmail", v -> assertThat(v).isNull())
                .hasPathSatisfying(
                        "$.invitedEmailHint",
                        v -> assertThat(v)
                                .isEqualTo(guest.email.substring(0, 2) + "***"
                                        + guest.email.substring(guest.email.indexOf('@'))))
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("PENDING"))
                .hasPathSatisfying("$.viewer", v -> assertThat(v).isNull());
        assertThat(guest.client.get("/api/public/invitations/" + token))
                .bodyJson()
                .hasPathSatisfying("$.invitedEmail", v -> assertThat(v).isEqualTo(guest.email))
                .hasPathSatisfying("$.viewer.ownCircle", v -> assertThat(v).isEqualTo(false))
                .hasPathSatisfying("$.viewer.alreadyMember", v -> assertThat(v).isEqualTo(false))
                .hasPathSatisfying("$.viewer.claimedByYou", v -> assertThat(v).isEqualTo(false));

        assertThat(guest.client.post("/api/invitations/" + token + "/accept"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.circleId", v -> assertThat(v).isEqualTo(Math.toIntExact(circle)))
                .hasPathSatisfying("$.circleName", v -> assertThat(v).isEqualTo("Rodzina"))
                .hasPathSatisfying("$.ownerName", v -> assertThat(v).isEqualTo("Ania"))
                .hasPathSatisfying("$.pendingVerification", v -> assertThat(v).isEqualTo(false));

        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying(
                        "$.members[0].displayName", v -> assertThat(v).isEqualTo("Tadeusz"))
                .hasPathSatisfying("$.members[0].email", v -> assertThat(v).isEqualTo(guest.email))
                .hasPathSatisfying(
                        "$.members[0].invitedEmail", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.invitations.length()", v -> assertThat(v).isEqualTo(0));

        MimeMessage accepted = single(deliverMailTo(owner.email));
        assertThat(Mails.subject(accepted)).isEqualTo("Tadeusz dołączył(a) do kręgu „Rodzina”");
        assertThat(Mails.text(accepted)).contains("/circles/" + circle).doesNotContain("dołączył(a) z adresem");
    }

    @Test
    void aNewPersonRegistersFromTheInvitationVerifiesAndJoinsWithAnotherAddress() {
        Person owner = verified("Ania");
        long circle = circle(owner, "Rodzina");
        String invited = uniqueEmail();
        owner.client.post(invitations(circle), emails(invited));

        MimeMessage invite = single(deliverMailTo(invited));
        assertThat(Mails.subject(invite)).isEqualTo("Ania zaprasza Cię do kręgu „Rodzina”");
        String token = inviteToken(invite);

        // D-3: the person registers with another address than the one invited
        String other = uniqueEmail();
        TestClient browser = client();
        assertThat(browser.post("/api/auth/register", """
                {"email":"%s","password":"%s","displayName":"Tadeusz","acceptPrivacyPolicy":true,"locale":"pl",
                 "returnPath":"/invite/%s"}""".formatted(other, PASSWORD, token)))
                .hasStatus(HttpStatus.CREATED);
        MimeMessage verification = single(deliverMailTo(other));
        assertThat(Mails.text(verification)).contains("next=/invite/" + token);

        // D-45: an unconfirmed account claims the invitation; it isn't a member yet
        assertThat(browser.post("/api/invitations/" + token + "/accept"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.pendingVerification", v -> assertThat(v).isEqualTo(true));
        assertThat(browser.post("/api/invitations/" + token + "/accept")).hasStatus(HttpStatus.OK);
        assertThat(browser.get("/api/public/invitations/" + token))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("PENDING"))
                .hasPathSatisfying("$.viewer.claimedByYou", v -> assertThat(v).isEqualTo(true));
        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying("$.members.length()", v -> assertThat(v).isEqualTo(0))
                .hasPathSatisfying(
                        "$.invitations[0].claimedByName", v -> assertThat(v).isEqualTo("Tadeusz"));
        assertThat(browser.get("/api/shared/circles/" + circle + "/members")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(deliverMailTo(owner.email)).isEmpty();

        // nobody else can use the claimed link
        Person intruder = verified("Marta");
        assertThat(intruder.client.get("/api/public/invitations/" + token))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("ACCEPTED"));
        assertThat(intruder.client.post("/api/invitations/" + token + "/accept"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("INVITATION_USED"));
        assertThat(intruder.client.post("/api/invitations/" + token + "/decline"))
                .hasStatus(HttpStatus.CONFLICT);

        // confirming the email makes a full member, without another click
        assertThat(browser.post("/api/auth/verify-email", "{\"token\":\"%s\"}".formatted(Mails.token(verification))))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(browser.get("/api/public/invitations/" + token))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("ACCEPTED"))
                .hasPathSatisfying("$.viewer.alreadyMember", v -> assertThat(v).isEqualTo(true));
        assertThat(browser.get("/api/shared/circles/" + circle + "/members")).hasStatus(HttpStatus.OK);
        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying("$.members[0].email", v -> assertThat(v).isEqualTo(other))
                .hasPathSatisfying(
                        "$.members[0].invitedEmail", v -> assertThat(v).isEqualTo(invited));
        assertThat(Mails.text(single(deliverMailTo(owner.email)))).contains("dołączył(a) z adresem " + other);
    }

    @Test
    void aReturnPathOtherThanAnInvitationIsRejected() {
        assertThat(client().post("/api/auth/register", """
                {"email":"%s","password":"%s","displayName":"X","acceptPrivacyPolicy":true,
                 "returnPath":"https://evil.example/invite/abcdefghijklmnopqrstuvwxyz"}""".formatted(uniqueEmail(), PASSWORD)))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void anInvitationIsSingleUse() {
        Person owner = verified("Ania");
        Person first = verified("Tadeusz");
        Person second = verified("Marta");
        long circle = circle(owner, "Rodzina");
        String token = invite(owner, circle, uniqueEmail());

        assertThat(first.client.post("/api/invitations/" + token + "/accept")).hasStatus(HttpStatus.OK);
        assertThat(second.client.post("/api/invitations/" + token + "/accept"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("INVITATION_USED"));
        assertThat(client().get("/api/public/invitations/" + token))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("ACCEPTED"));
    }

    @Test
    void expiredRevokedAndDeclinedLinksAreRefused() {
        Person owner = verified("Ania");
        Person guest = verified("Tadeusz");
        long circle = circle(owner, "Rodzina");

        String expired = invite(owner, circle, uniqueEmail());
        jdbc.update(
                "update invitations set expires_at = now() - interval '1 minute' where token_hash = encode(sha256(?::bytea), 'hex')",
                expired);
        assertThat(client().get("/api/public/invitations/" + expired))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("EXPIRED"));
        assertThat(guest.client.post("/api/invitations/" + expired + "/accept"))
                .hasStatus(HttpStatus.GONE)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("INVITATION_EXPIRED"));

        String revokedEmail = uniqueEmail();
        String revoked = invite(owner, circle, revokedEmail);
        long revokedId = invitationId(owner, circle, revokedEmail);
        assertThat(owner.client.delete(invitations(circle) + "/" + revokedId)).hasStatus(HttpStatus.OK);
        assertThat(client().get("/api/public/invitations/" + revoked))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("INVITATION_INVALID"));

        String declined = invite(owner, circle, uniqueEmail());
        assertThat(guest.client.post("/api/invitations/" + declined + "/decline"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(guest.client.post("/api/invitations/" + declined + "/accept"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("INVITATION_USED"));

        assertThat(client().get("/api/public/invitations/not-a-real-token")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(client().post("/api/invitations/" + declined + "/accept")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void resendingReplacesTheLinkAndReinvitingKeepsOneOpenInvitation() {
        Person owner = verified("Ania");
        long circle = circle(owner, "Rodzina");
        String invited = uniqueEmail();
        String oldToken = invite(owner, circle, invited);
        long id = invitationId(owner, circle, invited);

        assertThat(owner.client.post(invitations(circle) + "/" + id + "/resend"))
                .hasStatus(HttpStatus.OK);
        String newToken = inviteToken(single(deliverMailTo(invited)));
        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(client().get("/api/public/invitations/" + oldToken)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(client().get("/api/public/invitations/" + newToken)).hasStatus(HttpStatus.OK);

        assertThat(owner.client.post(invitations(circle), emails(invited.toUpperCase())))
                .bodyJson()
                .hasPathSatisfying("$.invitations.length()", v -> assertThat(v).isEqualTo(1))
                .hasPathSatisfying("$.invitations[0].id", v -> assertThat(v).isEqualTo(Math.toIntExact(id)));
    }

    @Test
    void invitingIsRefusedForMembersTheOwnerAndUnverifiedOwners() {
        Person owner = verified("Ania");
        Person member = verified("Tadeusz");
        long circle = circle(owner, "Rodzina");
        join(owner, circle, member);

        assertThat(owner.client.post(invitations(circle), emails(member.email)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ALREADY_MEMBER"))
                .hasPathSatisfying("$.params.email", v -> assertThat(v).isEqualTo(member.email));
        assertThat(owner.client.post(invitations(circle), emails(owner.email)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("CANNOT_JOIN_OWN_CIRCLE"));
        assertThat(owner.client.post(invitations(circle), emails("not-an-email")))
                .hasStatus(HttpStatus.BAD_REQUEST);

        String ownToken = invite(owner, circle, uniqueEmail());
        assertThat(owner.client.get("/api/public/invitations/" + ownToken))
                .bodyJson()
                .hasPathSatisfying("$.viewer.ownCircle", v -> assertThat(v).isEqualTo(true));
        assertThat(owner.client.post("/api/invitations/" + ownToken + "/accept"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("CANNOT_JOIN_OWN_CIRCLE"));

        String again = invite(owner, circle, uniqueEmail());
        assertThat(member.client.post("/api/invitations/" + again + "/accept"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ALREADY_MEMBER"));

        String unverifiedEmail = uniqueEmail();
        TestClient unverified = client().registered(unverifiedEmail, PASSWORD);
        long theirs = idOf(unverified.post("/api/me/circles", "{\"name\":\"Moi\"}"));
        assertThat(unverified.post(invitations(theirs), emails(uniqueEmail())))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("EMAIL_NOT_VERIFIED"));
    }

    // --- one-directional sharing and the member's side --------------------------------------------------------------

    @Test
    void beingInSomeonesCircleGivesNoRightsToTheirCircles() {
        Person owner = verified("Ania");
        Person member = verified("Tadeusz");
        long circle = circle(owner, "Rodzina");
        join(owner, circle, member);

        assertThat(member.client.get("/api/me/circles/" + circle)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(member.client.get("/api/me/circles/" + circle + "/members")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(member.client.put("/api/me/circles/" + circle, "{\"name\":\"Moje\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(member.client.delete("/api/me/circles/" + circle)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(member.client.post(invitations(circle), emails(uniqueEmail())))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(member.client.get("/api/me/circles"))
                .bodyJson()
                .hasPathSatisfying("$.circles.length()", v -> assertThat(v).isEqualTo(0));
        // And the owner isn't a member of anything because of their own circle
        assertThat(owner.client.get("/api/shared/circles"))
                .bodyJson()
                .hasPathSatisfying("$.circles.length()", v -> assertThat(v).isEqualTo(0));
    }

    @Test
    void membersSeeEachOtherByNameOnlyAndCanLeave() {
        Person owner = verified("Ania");
        Person tadeusz = verified("Tadeusz");
        Person marta = verified("Marta");
        Person outsider = verified("Obcy");
        long circle = circle(owner, "Rodzina");
        join(owner, circle, tadeusz);
        join(owner, circle, marta);

        MvcTestResult mine = tadeusz.client.get("/api/shared/circles");
        assertThat(mine)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.circles[0].name", v -> assertThat(v).isEqualTo("Rodzina"))
                .hasPathSatisfying(
                        "$.circles[0].owner.displayName", v -> assertThat(v).isEqualTo("Ania"))
                .hasPathSatisfying(
                        "$.circles[0].otherMembers[*].displayName",
                        v -> assertThat(v)
                                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
                                .containsExactly("Marta"));
        assertThat(body(mine)).doesNotContain(owner.email).doesNotContain(marta.email);

        MvcTestResult members = marta.client.get("/api/shared/circles/" + circle + "/members");
        assertThat(members)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.owner.displayName", v -> assertThat(v).isEqualTo("Ania"))
                .hasPathSatisfying("$.members.length()", v -> assertThat(v).isEqualTo(2))
                .hasPathSatisfying("$.members[1].you", v -> assertThat(v).isEqualTo(true));
        assertThat(body(members)).doesNotContain("@");
        assertThat(outsider.client.get("/api/shared/circles/" + circle + "/members"))
                .hasStatus(HttpStatus.NOT_FOUND);

        assertThat(marta.client.delete("/api/shared/circles/" + circle + "/membership"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(marta.client.get("/api/shared/circles/" + circle + "/members"))
                .hasStatus(HttpStatus.NOT_FOUND);

        assertThat(owner.client.delete("/api/me/circles/" + circle + "/members/" + userId(tadeusz.email)))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.members.length()", v -> assertThat(v).isEqualTo(0));
        assertThat(tadeusz.client.get("/api/shared/circles"))
                .bodyJson()
                .hasPathSatisfying("$.circles.length()", v -> assertThat(v).isEqualTo(0));
        // Removed silently: no email to the member (D-4)
        assertThat(deliverMailTo(tadeusz.email)).isEmpty();
    }

    @Test
    void aClaimCanBeDeclinedByItsHolderAndIsClearedByResend() {
        Person owner = verified("Ania");
        long circle = circle(owner, "Rodzina");
        String invited = uniqueEmail();

        TestClient first = unverified("Tadeusz");
        String token = invite(owner, circle, invited);
        assertThat(first.post("/api/invitations/" + token + "/accept")).hasStatus(HttpStatus.OK);

        // resend: new link, the claim is gone, so someone else may take the new one
        owner.client.post(invitations(circle) + "/" + invitationId(owner, circle, invited) + "/resend");
        String fresh = inviteToken(single(deliverMailTo(invited)));
        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying(
                        "$.invitations[0].claimedByName", v -> assertThat(v).isNull());

        TestClient second = unverified("Marta");
        assertThat(second.post("/api/invitations/" + fresh + "/accept")).hasStatus(HttpStatus.OK);
        assertThat(second.post("/api/invitations/" + fresh + "/decline")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(client().get("/api/public/invitations/" + fresh))
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("DECLINED"));
    }

    @Test
    void aClaimDoesNotOutliveTheInvitation() {
        Person owner = verified("Ania");
        long circle = circle(owner, "Rodzina");
        String invited = uniqueEmail();
        String token = invite(owner, circle, invited);

        String email = uniqueEmail();
        TestClient browser = client();
        assertThat(browser.register(email, PASSWORD, "Tadeusz")).hasStatus(HttpStatus.CREATED);
        assertThat(browser.post("/api/invitations/" + token + "/accept")).hasStatus(HttpStatus.OK);
        jdbc.update("update invitations set expires_at = now() - interval '1 minute' where email = ?", invited);

        userAccounts.markEmailVerified(userId(email));

        assertThat(jdbc.queryForObject(
                        "select count(*) from circle_members where circle_id = ?", Integer.class, circle))
                .isZero();
        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying("$.invitations[0].status", v -> assertThat(v).isEqualTo("EXPIRED"))
                .hasPathSatisfying(
                        "$.invitations[0].claimedByName", v -> assertThat(v).isNull());
    }

    @Test
    void confirmingTheEmailByAnyRouteCompletesEveryClaim() {
        Person ania = verified("Ania");
        Person ola = verified("Ola");
        long family = circle(ania, "Rodzina");
        long friends = circle(ola, "Przyjaciele");
        String email = uniqueEmail();
        TestClient browser = client();
        assertThat(browser.register(email, PASSWORD, "Tadeusz")).hasStatus(HttpStatus.CREATED);
        deliverMailTo(email);
        purgeMail();
        assertThat(browser.post("/api/invitations/" + invite(ania, family, uniqueEmail()) + "/accept"))
                .hasStatus(HttpStatus.OK);
        assertThat(browser.post("/api/invitations/" + invite(ola, friends, uniqueEmail()) + "/accept"))
                .hasStatus(HttpStatus.OK);

        // e.g. a password reset or Google linking: both go through UserAccounts.markEmailVerified
        userAccounts.markEmailVerified(userId(email));

        assertThat(browser.get("/api/shared/circles"))
                .bodyJson()
                .hasPathSatisfying("$.circles.length()", v -> assertThat(v).isEqualTo(2));
        List<MimeMessage> toAnia = deliverMailTo(ania.email);
        List<MimeMessage> toOla = deliverMailTo(ola.email);
        assertThat(toAnia)
                .singleElement()
                .satisfies(m -> assertThat(Mails.subject(m)).contains("Tadeusz"));
        assertThat(toOla)
                .singleElement()
                .satisfies(m -> assertThat(Mails.subject(m)).contains("Tadeusz"));
    }

    @Test
    void theJobExpiresPendingInvitations() {
        Person owner = verified("Ania");
        long circle = circle(owner, "Rodzina");
        String invited = uniqueEmail();
        invite(owner, circle, invited);
        jdbc.update("update invitations set expires_at = now() - interval '1 minute' where email = ?", invited);

        assertThat(invitationService.expireAndPurge()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("select status from invitations where email = ?", String.class, invited))
                .isEqualTo("EXPIRED");
        assertThat(owner.client.get("/api/me/circles/" + circle))
                .bodyJson()
                .hasPathSatisfying("$.invitations[0].status", v -> assertThat(v).isEqualTo("EXPIRED"));
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private record Person(String email, TestClient client) {}

    private Person verified(String name) {
        return verified(name, "pl");
    }

    private Person verified(String name, String language) {
        String email = uniqueEmail();
        TestClient client = client().language(language);
        assertThat(client.register(email, PASSWORD, name)).hasStatus(HttpStatus.CREATED);
        verifyEmail(email);
        deliverMailTo(email); // send the verification email now, so it doesn't count in later assertions
        purgeMail();
        return new Person(email, client);
    }

    /** A logged-in account whose email isn't confirmed; its verification email is drained. */
    private TestClient unverified(String name) {
        String email = uniqueEmail();
        TestClient client = client();
        assertThat(client.register(email, PASSWORD, name)).hasStatus(HttpStatus.CREATED);
        deliverMailTo(email);
        purgeMail();
        return client;
    }

    private static long circle(Person owner, String name) {
        MvcTestResult result = owner.client.post("/api/me/circles", "{\"name\":\"%s\"}".formatted(name));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return idOf(result);
    }

    /** Invites an address and returns the raw token from the email. */
    private String invite(Person owner, long circle, String email) {
        assertThat(owner.client.post(invitations(circle), emails(email))).hasStatus(HttpStatus.OK);
        return inviteToken(single(deliverMailTo(email)));
    }

    private void join(Person owner, long circle, Person member) {
        String token = invite(owner, circle, member.email);
        assertThat(member.client.post("/api/invitations/" + token + "/accept")).hasStatus(HttpStatus.OK);
        deliverMailTo(owner.email); // drain the "accepted" email
    }

    private long invitationId(Person owner, long circle, String email) {
        List<Number> ids = JsonPath.read(
                body(owner.client.get("/api/me/circles/" + circle)), "$.invitations[?(@.email == '" + email + "')].id");
        return ids.getFirst().longValue();
    }

    private long userId(String email) {
        Long id = jdbc.queryForObject("select id from users where email = ?", Long.class, email);
        return id == null ? -1 : id;
    }

    private static String invitations(long circle) {
        return "/api/me/circles/" + circle + "/invitations";
    }

    private static String emails(String... emails) {
        return "{\"emails\":["
                + String.join(
                        ",",
                        java.util.Arrays.stream(emails)
                                .map(e -> "\"" + e + "\"")
                                .toList()) + "]}";
    }

    private static MimeMessage single(List<MimeMessage> messages) {
        assertThat(messages).hasSize(1);
        purgeMail();
        return messages.getFirst();
    }

    private static void purgeMail() {
        try {
            greenMail.purgeEmailFromAllMailboxes();
        } catch (com.icegreen.greenmail.store.FolderException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String inviteToken(MimeMessage message) {
        Matcher matcher = INVITE_LINK.matcher(Mails.text(message));
        assertThat(matcher.find())
                .as("invitation link in " + Mails.text(message))
                .isTrue();
        return matcher.group(1);
    }

    private static long idOf(MvcTestResult result) {
        Number id = JsonPath.read(body(result), "$.id");
        return id.longValue();
    }

    private static String body(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
