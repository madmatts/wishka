package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import pl.wishka.auth.application.AccountDeletionService;
import pl.wishka.common.config.AppProperties;
import pl.wishka.notification.application.NotificationCleanup;
import pl.wishka.support.Mails;
import pl.wishka.support.TestClient;

/** Deleting an account: nothing about the person stays, anywhere (D-47), and others keep what is theirs (D-25). */
class AccountDeletionIT extends SharingFixture {

    @Autowired
    NotificationCleanup cleanup;

    @Autowired
    AccountDeletionService deletion;

    @Autowired
    AppProperties app;

    @Test
    void nothingAboutThePersonStaysInAnyTable() throws Exception {
        String name = "Zofia-" + UUID.randomUUID().toString().substring(0, 8);
        Person zofia = person(name);
        Person tomek = person("Tomek");
        Person kasia = person("Kasia");
        long zofiaId = userId(zofia);

        // Zofia's own things, seen by Tomek
        long family = circle(zofia, "Rodzina");
        join(family, tomek);
        long birthday = list(zofia, "Urodziny");
        long puzzle = itemOn(zofia, birthday, "Puzzle");
        share(zofia, birthday, family);
        invite(zofia, family, kasia.email());
        reserve(tomek, birthday, puzzle);
        UUID photo = photoOf(zofiaId);
        Path file = Path.of(app.imageStoragePath()).resolve(photo + ".jpg");
        assertThat(file).exists();

        // What others have about her: she joined Kasia's circle, was invited by Tomek and asks him about his
        // reservation
        long friends = circle(kasia, "Znajomi");
        invite(kasia, friends, zofia.email());
        long invitation = jdbc.queryForObject(
                "select id from invitations where circle_id = ? and email = ?", Long.class, friends, zofia.email());
        assertThat(zofia.client().post("/api/invitations/mine/" + invitation + "/accept"))
                .hasStatus(HttpStatus.OK);
        long tomeks = circle(tomek, "Klub");
        invite(tomek, tomeks, zofia.email());
        join(friends, tomek);
        long wanted = list(kasia, "Święta");
        long mug = itemOn(kasia, wanted, "Kubek");
        long scarf = itemOn(kasia, wanted, "Szalik");
        share(kasia, wanted, friends);
        reserve(tomek, wanted, mug);
        assertThat(zofia.client()
                        .post(
                                "/api/shared/lists/" + wanted + "/items/" + mug + "/conflict-request",
                                "{\"message\":\"%s\"}".formatted(name)))
                .hasStatus2xxSuccessful();
        reserve(zofia, wanted, scarf);
        jdbc.update(
                "insert into early_access_signups (email, locale, status, consent_at, confirm_token_hash,"
                        + " confirm_expires_at) values (?, 'pl', 'PENDING', now(), ?, now())",
                zofia.email(),
                name);
        client().login(zofia.email(), "zle-haslo-kota");
        dispatcher.dispatchDue();
        assertThat(traces(zofia.email(), name))
                .as("the search finds what is there")
                .isNotEmpty();
        assertThat(center(tomek)).contains(name);

        TestClient phone = client();
        assertThat(phone.login(zofia.email(), PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        delete(zofia);
        // Before the goodbye email is sent, only its own row holds the address
        assertThat(traces(zofia.email(), name)).containsExactly("outbox_events.recipient_email");
        assertThat(deliverMailTo(zofia.email()).stream().map(Mails::subject))
                .contains("Wishka: twoje konto zostało usunięte");
        assertThat(traces(zofia.email(), name)).isEmpty();

        assertThat(file).doesNotExist();
        assertThat(phone.get("/api/me")).as("logged out everywhere").hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(zofia.client().get("/api/me")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client().login(zofia.email(), PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);

        // D-25: her reservation still blocks the item, without her; Tomek's own reservation is untouched
        assertThat(jdbc.queryForMap("select user_id, status from reservations where item_id = ?", scarf))
                .containsEntry("user_id", null)
                .containsEntry("status", "CONFIRMED");
        assertThat(jdbc.queryForObject("select user_id from reservations where item_id = ?", Long.class, mug))
                .isEqualTo(userId(tomek));
        assertThat(reserveResult(tomek, wanted, scarf)).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(tomek.client().get("/api/shared/lists/" + wanted))).contains("Szalik");

        // ... and Tomek knows his gift for her isn't needed, without being told whose it was
        String tomeksCenter = center(tomek);
        assertThat(tomeksCenter).contains("RESERVED_LIST_GONE").doesNotContain(name, "Urodziny");
        assertThat((List<Map<String, String>>)
                        JsonPath.read(tomeksCenter, "$.notifications[?(@.type == 'RESERVED_LIST_GONE')].params"))
                .containsExactly(Map.of("itemName", "Puzzle"));
        var mail = deliverMailTo(tomek.email()).stream()
                .filter(message -> Mails.subject(message).contains("już nie istnieje"))
                .toList();
        assertThat(mail).hasSize(1);
        assertThat(Mails.text(mail.getFirst())).contains("Puzzle").doesNotContain(name, "Urodziny");
    }

    /** What a restore does: the old rows are back, the list of deleted ids comes from the newer database. */
    @Test
    void anAccountThatComesBackWithABackupIsDeletedAgain() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        long aniaId = userId(ania);
        long tomekId = userId(tomek);
        jdbc.update("insert into deleted_accounts select id, created_at, now() from users where id = ?", aniaId);
        // After a restore, a new account may get the id of one that was deleted
        jdbc.update(
                "insert into deleted_accounts select id, created_at - interval '1 day', now() from users where id = ?",
                tomekId);

        deletion.deleteRestoredAccounts();

        assertThat(jdbc.queryForList("select id from users where id in (?, ?)", Long.class, aniaId, tomekId))
                .containsExactly(tomekId);
        assertThat(ania.client().get("/api/me")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(deliverMailTo(ania.email()).stream().map(Mails::subject))
                .noneMatch(subject -> subject.contains("usunięte"));
    }

    @Test
    void someoneWithTheSameNameKeepsTheirNotifications() {
        Person leaving = person("Ania");
        Person staying = person("Ania");
        Person tomek = person("Tomek");
        for (Person ania : List.of(leaving, staying)) {
            invite(ania, circle(ania, "Rodzina"), tomek.email());
        }
        dispatcher.dispatchDue();
        assertThat(unread(tomek)).isEqualTo(2);

        delete(leaving);

        assertThat(unread(tomek)).isEqualTo(1);
        String path = JsonPath.read(center(tomek), "$.notifications[0].path");
        assertThat(tomek.client().get(path.replace("/invitations/", "/api/invitations/mine/")))
                .as("the one that still works")
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void aWaitingNotificationAboutThePersonIsNeverDelivered() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        invite(ania, circle(ania, "Rodzina"), tomek.email());

        delete(ania);

        assertThat(deliverMailTo(tomek.email()).stream().map(Mails::subject)).noneMatch(s -> s.contains("Ania"));
        assertThat(unread(tomek)).isZero();
    }

    @Test
    void deletingNeedsAPasswordFromTheLastMinutes() {
        Person ania = person("Ania");
        TestClient client = ania.client();

        assertThat(client().delete("/api/me")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client.delete("/api/me")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(body(client.delete("/api/me"))).contains("REAUTHENTICATION_REQUIRED");
        assertThat(reauthenticate(client, "zle-haslo-kota")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(client.delete("/api/me")).hasStatus(HttpStatus.FORBIDDEN);

        // Confirmed by one person, then somebody else logs in on the same browser
        assertThat(reauthenticate(client, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        Person tomek = person("Tomek");
        assertThat(client.login(tomek.email(), PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(client.delete("/api/me")).hasStatus(HttpStatus.FORBIDDEN);

        for (int i = 0; i < 10; i++) {
            reauthenticate(client, "zle-haslo-kota");
        }
        assertThat(reauthenticate(client, PASSWORD)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void readNotificationsStayTwoWeeksUnreadOnesNinetyDays() {
        Person ania = person("Ania");
        long id = userId(ania);
        notification(id, "read-13", 40, 13);
        notification(id, "read-15", 40, 15);
        notification(id, "unread-89", 89, null);
        notification(id, "unread-91", 91, null);
        event(id, "DONE", 29);
        event(id, "DONE", 31);
        event(id, "FAILED", 31);

        cleanup.deleteOld();

        assertThat(jdbc.queryForList(
                        "select params ->> 'circleName' from notifications where user_id = ? order by 1",
                        String.class,
                        id))
                .containsExactly("read-13", "unread-89");
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_events where recipient_user_id = ? and type = 'LIST_SHARED'",
                        Integer.class,
                        id))
                .isEqualTo(1);
    }

    @Test
    void sharingAListTellsOnlyThoseWhoCouldNotSeeItBefore() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        Person kasia = person("Kasia");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Znajomi");
        join(family, tomek);
        join(friends, tomek);
        join(friends, kasia);
        long birthday = list(ania, "Urodziny");
        itemOn(ania, birthday, "Puzzle");

        share(ania, birthday, family);
        dispatcher.dispatchDue();
        assertThat(unread(tomek)).isEqualTo(1);
        assertThat(center(tomek)).contains("LIST_SHARED", "\"path\":\"/shared/lists/" + birthday + "\"", "Urodziny");
        assertThat(deliverMailTo(tomek.email()).stream().map(Mails::subject)).contains("Ania: nowa lista „Urodziny”");
        assertThat(jdbc.queryForObject(
                        "select count(*) from shared_list_additions where wishlist_id = ?", Integer.class, birthday))
                .as("what was on it already isn't announced again")
                .isZero();

        share(ania, birthday, family, friends);
        share(ania, birthday);
        share(ania, birthday, family, friends);
        dispatcher.dispatchDue();
        assertThat(unread(tomek)).as("told once").isEqualTo(1);
        assertThat(unread(kasia)).isEqualTo(1);
        assertThat(unread(ania)).isZero();
    }

    private static void delete(Person person) {
        assertThat(reauthenticate(person.client(), PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(person.client().delete("/api/me")).hasStatus(HttpStatus.NO_CONTENT);
    }

    private static org.springframework.test.web.servlet.assertj.MvcTestResult reauthenticate(
            TestClient client, String password) {
        return client.post("/api/me/reauthenticate", "{\"password\":\"%s\"}".formatted(password));
    }

    /** Every text-like column of every table that contains the address or the name, as {@code table.column}. */
    private List<String> traces(String email, String name) {
        return jdbc.queryForList("""
                        select table_name || '.' || column_name from information_schema.columns
                        where table_schema = 'public' and table_name <> 'flyway_schema_history'
                          and (data_type in ('text', 'character varying', 'character', 'jsonb') or udt_name = 'citext')
                        order by 1
                        """, String.class).stream()
                .filter(column -> {
                    String[] parts = column.split("\\.");
                    return jdbc.queryForObject(
                            "select exists (select 1 from %s where %s::text ilike ? or %s::text ilike ?)"
                                    .formatted(parts[0], parts[1], parts[1]),
                            Boolean.class,
                            "%" + email + "%",
                            "%" + name + "%");
                })
                .toList();
    }

    private UUID photoOf(long ownerId) throws Exception {
        UUID id = UUID.randomUUID();
        Path storage = Files.createDirectories(Path.of(app.imageStoragePath()));
        Files.write(storage.resolve(id + ".jpg"), new byte[] {1});
        jdbc.update(
                "insert into item_images (id, owner_id, width, height, size_bytes, created_at) values (?, ?, 1, 1, 1, now())",
                id,
                ownerId);
        return id;
    }

    private static void invite(Person owner, long circle, String email) {
        assertThat(owner.client()
                        .post("/api/me/circles/" + circle + "/invitations", "{\"emails\":[\"%s\"]}".formatted(email)))
                .hasStatus2xxSuccessful();
    }

    private static void reserve(Person person, long list, long item) {
        assertThat(reserveResult(person, list, item)).hasStatus2xxSuccessful();
    }

    private static org.springframework.test.web.servlet.assertj.MvcTestResult reserveResult(
            Person person, long list, long item) {
        return person.client().post("/api/shared/lists/" + list + "/items/" + item + "/reservation", "{}");
    }

    private void notification(long userId, String name, int createdDaysAgo, Integer readDaysAgo) {
        jdbc.update("""
                insert into notifications (user_id, type, params, path, created_at, read_at)
                values (?, 'X', jsonb_build_object('circleName', ?::text), '/circles',
                        now() - make_interval(days => ?), now() - make_interval(days => ?::int))
                """, userId, name, createdDaysAgo, readDaysAgo);
    }

    private void event(long userId, String status, int processedDaysAgo) {
        jdbc.update("""
                insert into outbox_events (type, recipient_user_id, status, processed_at)
                values ('LIST_SHARED', ?, ?, now() - make_interval(days => ?))
                """, userId, status, processedDaysAgo);
    }

    private static String center(Person person) {
        return body(person.client().get("/api/notifications"));
    }

    private static int unread(Person person) {
        return JsonPath.<Integer>read(body(person.client().get("/api/notifications/unread-count")), "$.count");
    }
}
