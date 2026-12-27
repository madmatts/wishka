package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.sharing.application.ListAdditionsService;
import pl.wishka.support.Mails;
import pl.wishka.support.TestBrowser;

/** Phase 7: the three channels, preferences, push devices, and "new items on a shared list". */
class NotificationCenterIT extends SharingFixture {

    @Autowired
    NotificationPublisher publisher;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    ListAdditionsService additions;

    @Test
    void anEventReachesAllThreeChannelsAndOnlyItsRecipient() {
        Person kasia = person("Kasia");
        Person stranger = person("Obcy");
        TestBrowser phone = browserOf(kasia, 201);

        joined(kasia, "Tadeusz");

        assertThat(mailSubjects(kasia)).contains("Tadeusz dołączył(a) do kręgu „Rodzina”");
        String center = body(kasia.client().get("/api/notifications"));
        assertThat((String) JsonPath.read(center, "$.notifications[0].type")).isEqualTo("CIRCLE_INVITATION_ACCEPTED");
        assertThat((String) JsonPath.read(center, "$.notifications[0].path")).isEqualTo("/circles/7");
        assertThat((Map<String, String>) JsonPath.read(center, "$.notifications[0].params"))
                .as("only what is shown: no links, no addresses")
                .isEqualTo(Map.of("memberName", "Tadeusz", "circleName", "Rodzina"));
        assertThat(phone.received()).hasSize(1);
        assertThat(phone.received().getFirst())
                .contains("\"title\":\"Wishka\"", "Tadeusz dołączył(a) do kręgu „Rodzina”.", "\"path\":\"/circles/7\"");
        assertThat(phone.requests().getFirst().contentEncoding()).isEqualTo("aes128gcm");
        assertThat(phone.requests().getFirst().authorization()).startsWith("vapid t=");

        assertThat(unread(stranger)).isZero();
        Number id = JsonPath.read(center, "$.notifications[0].id");
        assertThat(stranger.client().post("/api/notifications/" + id + "/read")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(unread(kasia)).isEqualTo(1);
        assertThat(client().get("/api/notifications")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void readingAndPaging() {
        Person kasia = person("Kasia");
        for (int i = 1; i <= 23; i++) {
            joined(kasia, "Osoba " + i);
        }

        String first = body(kasia.client().get("/api/notifications"));
        List<Map<String, Object>> page = JsonPath.read(first, "$.notifications");
        assertThat(page).hasSize(20);
        assertThat(first).contains("Osoba 23").doesNotContain("\"Osoba 3\"");
        Number before = JsonPath.read(first, "$.nextBefore");
        String second = body(kasia.client().get("/api/notifications?before=" + before));
        assertThat((List<?>) JsonPath.read(second, "$.notifications")).hasSize(3);
        assertThat((Object) JsonPath.read(second, "$.nextBefore")).isNull();

        String read = "/api/notifications/" + page.getFirst().get("id") + "/read";
        assertThat(kasia.client().post(read)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(kasia.client().post(read)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(unread(kasia)).isEqualTo(22);
        assertThat(kasia.client().post("/api/notifications/read-all")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(unread(kasia)).isZero();
    }

    @Test
    void preferencesAreFollowedPerChannelButAccountEmailsAlwaysArrive() {
        Person kasia = person("Kasia");
        TestBrowser phone = browserOf(kasia, 201);
        String all = body(kasia.client().get("/api/me/notification-preferences"));
        assertThat((List<Boolean>) JsonPath.read(all, "$.preferences[*]['email','inApp','push']"))
                .as("everything is on by default")
                .doesNotContain(false);
        assertThat(all).doesNotContain("ACCOUNT_", "EARLY_ACCESS_");

        assertThat(prefer(kasia, "CIRCLE_INVITATION_ACCEPTED", false, true, false))
                .hasStatus(HttpStatus.OK);
        joined(kasia, "Tadeusz");

        assertThat(unread(kasia)).isEqualTo(1);
        assertThat(phone.requests()).isEmpty();
        assertThat(mailSubjects(kasia)).noneMatch(subject -> subject.contains("Tadeusz"));

        assertThat(prefer(kasia, "CIRCLE_INVITATION_ACCEPTED", true, false, true))
                .hasStatus(HttpStatus.OK);
        joined(kasia, "Marta");
        assertThat(unread(kasia)).isEqualTo(1);
        assertThat(phone.requests()).hasSize(1);
        assertThat(mailSubjects(kasia)).anyMatch(subject -> subject.contains("Marta"));

        assertThat(prefer(kasia, "ACCOUNT_PASSWORD_RESET", false, false, false)).hasStatus(HttpStatus.BAD_REQUEST);
        jdbc.update(
                "insert into notification_preferences values (?, 'ACCOUNT_PASSWORD_RESET', 'EMAIL', false)",
                userId(kasia));
        assertThat(client().post("/api/auth/password-reset/request", "{\"email\":\"%s\"}".formatted(kasia.email())))
                .hasStatus2xxSuccessful();
        assertThat(mailSubjects(kasia)).contains("Wishka: ustaw nowe hasło");
        assertThat(unread(kasia)).as("account emails are email only").isEqualTo(1);
    }

    @Test
    void aBrowserThePushServiceForgotIsRemovedAndABrokenOneIsRetriedWithoutRepeatingOtherChannels() {
        Person kasia = person("Kasia");
        TestBrowser gone = browserOf(kasia, 410);
        joined(kasia, "Tadeusz");
        assertThat(gone.requests()).hasSize(1);
        assertThat(browsers(kasia)).isZero();
        assertThat(outboxStatus(kasia)).isEqualTo("DONE");

        TestBrowser broken = browserOf(kasia, 503);
        joined(kasia, "Marta");
        assertThat(broken.requests()).hasSize(1);
        assertThat(browsers(kasia)).isEqualTo(1);
        assertThat(outboxStatus(kasia)).isEqualTo("PENDING");
        jdbc.update("update outbox_events set next_attempt_at = now() where recipient_user_id = ?", userId(kasia));
        dispatcher.dispatchDue();
        assertThat(broken.requests()).hasSize(2);
        assertThat(unread(kasia)).as("once per event").isEqualTo(2);
        assertThat(mailSubjects(kasia).stream().filter(subject -> subject.contains("Marta")))
                .hasSize(1);

        TestBrowser working = browserOf(kasia, 201);
        joined(kasia, "Ola");
        assertThat(working.requests()).hasSize(1);
        assertThat(outboxStatus(kasia)).as("one browser got it, no retry").isEqualTo("DONE");
    }

    @Test
    void aPushAddressInsideOurNetworkIsNeverCalled() {
        Person kasia = person("Kasia");
        TestBrowser keys = new TestBrowser();
        jdbc.update(
                "insert into push_subscriptions (user_id, endpoint, p256dh, auth) values (?, ?, ?, ?)",
                userId(kasia),
                "https://169.254.169.254/latest/" + keys.auth(),
                keys.p256dh(),
                keys.auth());

        joined(kasia, "Tadeusz");

        assertThat(browsers(kasia)).isZero();
        assertThat(outboxStatus(kasia)).isEqualTo("DONE");
    }

    @Test
    void aBrowserBelongsToWhoeverUsedItLast() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        TestBrowser tablet = new TestBrowser();
        String key = JsonPath.read(body(ania.client().get("/api/push/vapid-public-key")), "$.publicKey");
        assertThat(key).isEqualTo(TestBrowser.VAPID.publicKey());

        assertThat(ania.client().post("/api/push/subscriptions", tablet.subscriptionJson()))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(tomek.client().post("/api/push/subscriptions", tablet.subscriptionJson()))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(browsers(ania)).isZero();
        assertThat(browsers(tomek)).isEqualTo(1);

        String endpoint = "{\"endpoint\":\"%s\"}".formatted(tablet.httpsEndpoint());
        assertThat(ania.client().delete("/api/push/subscriptions", endpoint)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(browsers(tomek)).as("someone else's stays").isEqualTo(1);
        assertThat(tomek.client().delete("/api/push/subscriptions", endpoint)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(browsers(tomek)).isZero();

        assertThat(ania.client()
                        .post(
                                "/api/push/subscriptions",
                                tablet.subscriptionJson().replace("https:", "http:")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(ania.client()
                        .post(
                                "/api/push/subscriptions",
                                tablet.subscriptionJson().replace(tablet.p256dh(), "AAAA")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        for (int i = 0; i < 12; i++) {
            assertThat(ania.client().post("/api/push/subscriptions", new TestBrowser().subscriptionJson()))
                    .hasStatus(HttpStatus.NO_CONTENT);
        }
        assertThat(browsers(ania)).isEqualTo(10);
    }

    @Test
    void aPasswordResetStopsPushOnEveryDevice() {
        Person kasia = person("Kasia");
        browserOf(kasia, 201);
        client().post("/api/auth/password-reset/request", "{\"email\":\"%s\"}".formatted(kasia.email()));
        String token = Mails.token(deliverMailTo(kasia.email()).getLast());

        assertThat(client().post("/api/auth/password-reset/confirm", """
                {"token":"%s","password":"nowe-haslo-kota-9"}""".formatted(token)))
                .hasStatus2xxSuccessful();

        assertThat(browsers(kasia)).isZero();
    }

    @Test
    void membersHearOnceAboutNewItemsWhenTheOwnerStopsAdding() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        Person outsider = person("Ola");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Znajomi");
        join(family, tomek);
        join(friends, tomek);
        long birthday = list(ania, "Urodziny");
        long secret = list(ania, "Prywatna");
        share(ania, birthday, family, friends);
        itemOn(ania, birthday, "Puzzle");
        itemOn(ania, birthday, "Kubek");
        long removed = itemOn(ania, birthday, "Pomyłka");
        ania.client().delete("/api/me/wishlists/" + birthday + "/items/" + removed);
        itemOn(ania, secret, "Tajne");

        assertThat(additions.settled()).as("still adding").doesNotContain(birthday, secret);
        jdbc.update(
                "update shared_list_additions set added_at = added_at - interval '16 minutes' where wishlist_id in (?, ?)",
                birthday,
                secret);
        assertThat(additions.settled()).contains(birthday, secret);
        additions.announce(birthday);
        additions.announce(secret);
        additions.announce(birthday);
        dispatcher.dispatchDue();

        String center = body(tomek.client().get("/api/notifications"));
        assertThat((List<String>) JsonPath.read(center, "$.notifications[*].type"))
                .containsExactly("SHARED_LIST_ITEM_ADDED", "LIST_SHARED");
        assertThat((String) JsonPath.read(center, "$.notifications[0].path")).isEqualTo("/shared/lists/" + birthday);
        assertThat((Map<String, String>) JsonPath.read(center, "$.notifications[0].params"))
                .isEqualTo(Map.of("ownerName", "Ania", "listName", "Urodziny", "count", "2"));
        var mail = deliverMailTo(tomek.email()).getLast();
        assertThat(Mails.subject(mail)).isEqualTo("Nowe rzeczy na liście „Urodziny” (Ania)");
        assertThat(Mails.text(mail)).contains("Puzzle", "Kubek").doesNotContain("Pomyłka", "Tajne", "jeszcze");
        assertThat(Mails.html(mail)).contains("Puzzle").doesNotContain("Pomyłka");
        assertThat(unread(ania)).isZero();
        assertThat(unread(outsider)).isZero();
    }

    @Test
    void anInvitationInTheAppOpensOnlyForTheConfirmedInvitedAddressAndStoresNoLink() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        Person other = person("Inny");
        Person unconfirmed = unverified("Ktoś");
        long family = circle(ania, "Rodzina");
        invite(ania, family, tomek.email());
        invite(ania, family, unconfirmed.email());
        dispatcher.dispatchDue();

        assertThat(unread(unconfirmed)).as("may not be the invited person").isZero();
        String center = body(tomek.client().get("/api/notifications"));
        assertThat((Map<String, String>) JsonPath.read(center, "$.notifications[0].params"))
                .isEqualTo(Map.of("inviterName", "Ania", "circleName", "Rodzina"));
        String path = JsonPath.read(center, "$.notifications[0].path");
        assertThat(path).matches("/invitations/\\d+");
        String api = path.replace("/invitations/", "/api/invitations/mine/");

        assertThat(client().get(api)).hasStatus(HttpStatus.UNAUTHORIZED);
        for (Person stranger : List.of(other, ania, unconfirmed)) {
            assertThat(stranger.client().get(api)).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(stranger.client().post(api + "/accept")).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(stranger.client().post(api + "/decline")).hasStatus(HttpStatus.NOT_FOUND);
        }
        assertThat(body(tomek.client().get(api))).contains("\"circleName\":\"Rodzina\"", "\"status\":\"PENDING\"");
        assertThat(tomek.client().post(api + "/accept")).hasStatus(HttpStatus.OK);
        assertThat(body(tomek.client().get("/api/shared/circles"))).contains("Rodzina");
        assertThat(tomek.client().post(api + "/decline")).hasStatus4xxClientError();
    }

    private void joined(Person recipient, String memberName) {
        long id = userId(recipient);
        transactions.executeWithoutResult(status -> publisher.publish(NotificationEvent.of(
                        NotificationType.CIRCLE_INVITATION_ACCEPTED,
                        Recipient.user(id),
                        Map.of(
                                "circleName", "Rodzina",
                                "memberName", memberName,
                                "memberEmail", "tajny@example.com",
                                "invitedEmail", "tajny@example.com",
                                "otherAddress", "false",
                                "actionUrl", "http://wishka.test/circles/7"))
                .mentioning(id)));
        dispatcher.dispatchDue();
    }

    private static void invite(Person owner, long circle, String email) {
        assertThat(owner.client()
                        .post("/api/me/circles/" + circle + "/invitations", "{\"emails\":[\"%s\"]}".formatted(email)))
                .hasStatus2xxSuccessful();
    }

    private static MvcTestResult prefer(Person person, String type, boolean email, boolean inApp, boolean push) {
        return person.client().put("/api/me/notification-preferences", """
                {"preferences":[{"type":"%s","email":%s,"inApp":%s,"push":%s}]}""".formatted(type, email, inApp, push));
    }

    private TestBrowser browserOf(Person person, int status) {
        TestBrowser browser = new TestBrowser();
        browser.register(jdbc, userId(person), status);
        return browser;
    }

    private static int unread(Person person) {
        return JsonPath.<Integer>read(body(person.client().get("/api/notifications/unread-count")), "$.count");
    }

    private List<String> mailSubjects(Person person) {
        return deliverMailTo(person.email()).stream().map(Mails::subject).toList();
    }

    private int browsers(Person person) {
        return jdbc.queryForObject(
                "select count(*) from push_subscriptions where user_id = ?", Integer.class, userId(person));
    }

    private String outboxStatus(Person person) {
        return jdbc.queryForObject(
                "select status from outbox_events where recipient_user_id = ? order by id desc limit 1",
                String.class,
                userId(person));
    }
}
