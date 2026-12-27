package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.reservation.application.DueDateService;
import pl.wishka.support.Mails;

/** Reservations and conflicts (Phase 6). What the owner sees meanwhile: {@link SpoilerProtectionIT}. */
class ReservationIT extends SharingFixture {

    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    @Autowired
    DueDateService dueDates;

    Person ania;
    Person tomek;
    Person kasia;
    long family;
    long list;
    long item;

    @BeforeEach
    void familyWithOneItem() {
        ania = person("Ania Właścicielka");
        tomek = person("ZZ_CANARY_RESERVER");
        kasia = person("Kasia Pytająca");
        family = circle(ania, "Rodzina");
        join(family, tomek);
        join(family, kasia);
        list = list(ania, "Urodziny");
        item = itemOn(ania, list, "Puzzle");
        share(ania, list, family);
    }

    // --- reserving --------------------------------------------------------------------------------------------------

    @Test
    void reservingIsSeenByGiversWithoutTheReserversIdentity() {
        String token = shareToken(ania, list);
        reserve(tomek, list, item);

        assertThat(status(tomek, list)).isEqualTo("RESERVED_BY_YOU");
        assertThat(status(kasia, list)).isEqualTo("RESERVED");
        String kasiasView = body(kasia.client().get("/api/shared/lists/" + list));
        assertThat((Object) JsonPath.read(kasiasView, "$.items[0].reservation.dueAt"))
                .isNull();
        String publicView = body(client().get("/api/public/lists/" + token));
        assertThat((Boolean) JsonPath.read(publicView, "$.items[0].reserved")).isTrue();
        assertThat((Boolean) JsonPath.read(publicView, "$.items[0].reservedByYou"))
                .isFalse();
        for (String view : List.of(kasiasView, publicView)) {
            assertThat(view).doesNotContain("ZZ_CANARY_RESERVER").doesNotContain(tomek.email());
        }

        MimeMessage mail = onlyMail(tomek);
        assertThat(Mails.subject(mail)).isEqualTo("Rezerwacja potwierdzona");
        assertThat(Mails.text(mail)).contains("Puzzle").contains("Urodziny").contains("Ania Właścicielka");
        assertThat(Mails.html(mail)).contains("Puzzle").contains("http://wishka.test/reservations");
        assertThat(mailTo(ania)).isEmpty();
    }

    @Test
    void anItemOnSeveralListsIsReservedOnce() {
        long christmas = list(ania, "Gwiazdka");
        ania.client().post("/api/me/wishlists/" + christmas + "/items/" + item);
        share(ania, christmas, family);
        reserve(tomek, list, item);

        assertThat(status(kasia, christmas)).isEqualTo("RESERVED");
        assertCode(tryReserve(kasia, christmas, item, "{}"), HttpStatus.CONFLICT, "RESERVATION_TAKEN");
    }

    @Test
    void ofManyPeopleReservingAtOnceExactlyOneSucceeds() throws Exception {
        List<Person> givers = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Person giver = person("Osoba " + i);
            join(family, giver);
            givers.add(giver);
        }
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> attempts = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (Person giver : givers) {
                attempts.add(pool.submit(() -> {
                    start.await();
                    return tryReserve(giver, list, item, "{}").getResponse().getStatus();
                }));
            }
            start.countDown();
        }
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> attempt : attempts) {
            statuses.add(attempt.get());
        }
        assertThat(statuses).filteredOn(code -> code == 201).hasSize(1);
        assertThat(statuses).filteredOn(code -> code == 409).hasSize(19);
    }

    @Test
    void onlyConfirmedAccountsThatSeeTheListReserve() {
        String token = shareToken(ania, list);
        Person stranger = person("Obcy");
        Person unconfirmed = unverified("Nowa");
        join(family, unconfirmed);
        String byLink = "/api/lists/" + token + "/items/" + item;

        assertThat(client().post(byLink + "/reservation", "{}")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client().post("/api/shared/lists/" + list + "/items/" + item + "/reservation", "{}"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertCode(tryReserve(unconfirmed, list, item, "{}"), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
        assertCode(
                unconfirmed.client().post(byLink + "/reservation", "{}"), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
        assertCode(tryReserve(stranger, list, item, "{}"), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        // The owner: exactly as if the list didn't exist (D-35)
        assertCode(tryReserve(ania, list, item, "{}"), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertCode(ania.client().post(byLink + "/reservation", "{}"), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertCode(ania.client().post(byLink + "/conflict-request", "{}"), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        // An item of hers that isn't on this list
        long secret = item(ania, "Tajne");
        assertCode(tryReserve(tomek, list, secret, "{}"), HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND");

        assertThat(stranger.client().post(byLink + "/reservation", "{}")).hasStatus(HttpStatus.CREATED);
        String view = body(stranger.client().get("/api/public/lists/" + token));
        assertThat((Boolean) JsonPath.read(view, "$.items[0].reservedByYou")).isTrue();
    }

    @Test
    void archivedItemsCannotBeReserved() {
        setStatus("BOUGHT_BY_OWNER");
        assertCode(tryReserve(tomek, list, item, "{}"), HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND");
    }

    @Test
    void reservingTooOftenIsLimited() {
        jdbc.update(
                "insert into email_rate_limits (action, email, window_start, attempts) values ('reservation-changes', ?, now(), 60)",
                "user:" + userId(tomek));
        assertCode(tryReserve(tomek, list, item, "{}"), HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");
    }

    // --- due dates (D-37) -------------------------------------------------------------------------------------------

    @Test
    void theDueDateIsChosenOrTheOccasionOrInSevenDays() {
        LocalDate today = LocalDate.now(ZONE);
        long plain = reserve(tomek, list, item);
        assertThat(dueDate(tomek)).isEqualTo(today.plusDays(7));
        assertThat(tomek.client().delete("/api/reservations/" + plain)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(ania.client().put("/api/me/wishlists/" + list, """
                {"name":"Urodziny","occasion":"BIRTHDAY","occasionDate":"%s"}""".formatted(today.plusDays(30))))
                .hasStatus(HttpStatus.OK);
        long withOccasion = reserve(tomek, list, item);
        assertThat(dueDate(tomek)).isEqualTo(today.plusDays(30));

        LocalDate chosen = today.plusDays(3);
        assertThat(patchDue(tomek, withOccasion, chosen)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(dueDate(tomek)).isEqualTo(chosen);
        assertCode(patchDue(tomek, withOccasion, today.minusDays(1)), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertCode(patchDue(tomek, withOccasion, today.plusYears(3)), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertCode(patchDue(kasia, withOccasion, chosen), HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND");
    }

    @Test
    void theReserverIsRemindedOnceAndThenTheItemIsReleased() {
        long id = reserve(tomek, list, item);
        jdbc.update("update reservations set remind_at = now() - interval '1 minute' where id = ?", id);
        dueDates.remindDueSoon();
        dueDates.remindDueSoon();
        assertThat(subjects(tomek)).containsExactly("Rezerwacja potwierdzona", "Wkrótce mija termin Twojej rezerwacji");

        dueDates.expireOverdue();
        assertThat(status(tomek, list)).isEqualTo("RESERVED_BY_YOU");
        jdbc.update("update reservations set due_at = now() - interval '1 minute' where id = ?", id);
        dueDates.expireOverdue();

        assertThat(status(kasia, list)).isEqualTo("AVAILABLE");
        assertThat(subjects(tomek)).contains("Twoja rezerwacja wygasła");
        assertThat(ended(tomek, "status")).isEqualTo("EXPIRED");
        assertThat(patchDue(tomek, id, LocalDate.now(ZONE).plusDays(2))).hasStatus(HttpStatus.NOT_FOUND);
        reserve(kasia, list, item);
        assertThat(mailTo(ania)).isEmpty();
    }

    // --- cancel, bought ---------------------------------------------------------------------------------------------

    @Test
    void onlyTheReserverCancels() {
        long id = reserve(tomek, list, item);
        assertCode(kasia.client().delete("/api/reservations/" + id), HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND");
        assertCode(ania.client().delete("/api/reservations/" + id), HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND");
        assertCode(
                kasia.client().post("/api/reservations/" + id + "/fulfilled"),
                HttpStatus.NOT_FOUND,
                "RESERVATION_NOT_FOUND");

        assertThat(tomek.client().delete("/api/reservations/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(status(kasia, list)).isEqualTo("AVAILABLE");
        assertThat(subjects(tomek)).contains("Rezerwacja anulowana");
        assertCode(tomek.client().delete("/api/reservations/" + id), HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND");
    }

    @Test
    void aBoughtGiftStaysBlockedAndNeverExpiresButCanBeTakenBack() {
        long id = reserve(tomek, list, item);
        assertThat(tomek.client().post("/api/reservations/" + id + "/fulfilled"))
                .hasStatus(HttpStatus.NO_CONTENT);
        jdbc.update("update reservations set due_at = now() - interval '1 day' where id = ?", id);
        dueDates.expireOverdue();

        assertThat(status(kasia, list)).isEqualTo("RESERVED");
        assertThat(status(tomek, list)).isEqualTo("RESERVED_BY_YOU");
        assertCode(tryReserve(kasia, list, item, "{}"), HttpStatus.CONFLICT, "RESERVATION_TAKEN");
        assertThat(ended(tomek, "status")).isEqualTo("FULFILLED");

        assertThat(tomek.client().delete("/api/reservations/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(status(kasia, list)).isEqualTo("AVAILABLE");
    }

    @Test
    void theReservationOutlivesTheAccessAndTheList() {
        reserve(tomek, list, item);
        share(ania, list);
        assertThat(tomek.client().get("/api/shared/lists/" + list)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mine(tomek, "$.active[0].listName")).isEqualTo("Urodziny");

        assertThat(ania.client().delete("/api/me/wishlists/" + list)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mine(tomek, "$.active[0].listName")).isNull();
        assertThat(mine(tomek, "$.active[0].ownerName")).isEqualTo("Ania Właścicielka");
        assertThat(mine(tomek, "$.active[0].reservations[0].itemName")).isEqualTo("Puzzle");
    }

    // --- conflicts --------------------------------------------------------------------------------------------------

    @Test
    void askingTheReserverSendsThemTheAskersAddressAndNothingBack() {
        reserve(tomek, list, item);
        tomek.client().patch("/api/me", "{\"locale\":\"en\"}");

        MvcTestResult asked = ask(kasia, "{\"message\":\"Kupimy <b>razem</b>?\"}");
        assertThat(asked).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(asked)).isEmpty();

        MimeMessage mail = deliverMailTo(tomek.email()).getLast();
        assertThat(Mails.subject(mail)).isEqualTo("Kasia Pytająca is asking about your reservation");
        assertThat(replyTo(mail)).isEqualTo(kasia.email());
        assertThat(Mails.text(mail)).contains(kasia.email()).contains("Kupimy <b>razem</b>?");
        assertThat(Mails.html(mail)).contains("Kupimy &lt;b&gt;razem&lt;/b&gt;?");
        assertThat(mailTo(kasia)).isEmpty();
        assertThat(mailTo(ania)).isEmpty();
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_events where payload::text like '%' || ? || '%'",
                        Integer.class, kasia.email()))
                .as("the asker's address doesn't stay in the outbox")
                .isZero();
    }

    @Test
    void askingNeedsSomeoneElsesReservationAndIsLimited() {
        assertCode(ask(kasia, "{}"), HttpStatus.CONFLICT, "ITEM_NOT_RESERVED");
        reserve(tomek, list, item);
        assertCode(ask(tomek, "{}"), HttpStatus.CONFLICT, "ITEM_NOT_RESERVED");
        assertCode(
                ask(kasia, "{\"message\":\"%s\"}".formatted("a".repeat(301))),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED");
        assertThat(ask(kasia, "{}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(ask(kasia, "{}")).hasStatus(HttpStatus.NO_CONTENT);
        assertCode(ask(kasia, "{}"), HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");
    }

    @Test
    void theReserverLearnsWhatTheOwnerChanged() {
        reserve(tomek, list, item);

        edit("Puzzle", "Opis dla bliskich!", "39.99", "inna notatka");
        assertThat(subjects(tomek))
                .as("a note and punctuation are silent (D-20)")
                .containsExactly("Rezerwacja potwierdzona");

        edit("Puzzle 2000", "Opis dla bliskich!", "249.00", "inna notatka");
        MimeMessage mail = deliverMailTo(tomek.email()).getLast();
        assertThat(Mails.subject(mail)).isEqualTo("Zarezerwowany prezent się zmienił");
        assertThat(Mails.text(mail).replace('\u00a0', ' '))
                .contains("Nowa nazwa: Puzzle 2000")
                .contains("Cena: 39,99 zł → 249,00 zł")
                .doesNotContain("link do sklepu")
                .doesNotContain("notatka");

        assertThat(mine(tomek, "$.active[0].reservations[0].itemName")).isEqualTo("Puzzle 2000");
        assertThat(mine(tomek, "$.active[0].reservations[0].changes.previousName"))
                .isEqualTo("Puzzle");
        assertThat(mine(tomek, "$.active[0].reservations[0].changes.previousPrice"))
                .isEqualTo(39.99);
        assertThat(mailTo(ania)).isEmpty();
    }

    @Test
    void whenTheOwnerBuysOrDeletesTheItemTheReservationEnds() {
        reserve(tomek, list, item);
        setStatus("BOUGHT_BY_OWNER");
        assertThat(subjects(tomek)).contains("Ania Właścicielka już ma zarezerwowaną rzecz");
        assertThat(ended(tomek, "status")).isEqualTo("CANCELLED");
        assertThat(ended(tomek, "ownerAction")).isEqualTo("BOUGHT");

        setStatus("ACTIVE");
        assertThat(status(kasia, list)).isEqualTo("AVAILABLE");
        reserve(kasia, list, item);
        setStatus("DELETED");
        assertThat(subjects(kasia)).contains("Zarezerwowana rzecz została usunięta");
        assertThat(ended(kasia, "ownerAction")).isEqualTo("DELETED");
        assertThat(mailTo(ania)).isEmpty();
    }

    @Test
    void anAlreadyBoughtGiftIsStillReportedWhenTheOwnerBuysTheItem() {
        long id = reserve(tomek, list, item);
        tomek.client().post("/api/reservations/" + id + "/fulfilled");
        setStatus("BOUGHT_BY_OWNER");
        assertThat(subjects(tomek)).contains("Ania Właścicielka już ma zarezerwowaną rzecz");
        assertThat(ended(tomek, "status")).isEqualTo("FULFILLED");
        assertThat(ended(tomek, "ownerAction")).isEqualTo("BOUGHT");
    }

    @Test
    void receivingTheGiftFulfilsTheReservationSilentlyAndCanBeUndone() {
        reserve(tomek, list, item);
        setStatus("RECEIVED_AS_GIFT");
        assertThat(ended(tomek, "status")).isEqualTo("FULFILLED");

        setStatus("ACTIVE");
        assertThat(mine(tomek, "$.active[0].reservations[0].status")).isEqualTo("CONFIRMED");
        assertThat(status(kasia, list)).isEqualTo("RESERVED");
        assertThat(subjects(tomek)).containsExactly("Rezerwacja potwierdzona");
    }

    // --- helpers ----------------------------------------------------------------------------------------------------

    private static MvcTestResult tryReserve(Person giver, long list, long item, String json) {
        return giver.client().post("/api/shared/lists/" + list + "/items/" + item + "/reservation", json);
    }

    private static long reserve(Person giver, long list, long item) {
        return created(tryReserve(giver, list, item, "{}"));
    }

    private MvcTestResult ask(Person giver, String json) {
        return giver.client().post("/api/shared/lists/" + list + "/items/" + item + "/conflict-request", json);
    }

    private static MvcTestResult patchDue(Person giver, long id, LocalDate date) {
        return giver.client().patch("/api/reservations/" + id, "{\"dueDate\":\"%s\"}".formatted(date));
    }

    private void setStatus(String status) {
        assertThat(ania.client().patch("/api/me/items/" + item + "/status", "{\"status\":\"%s\"}".formatted(status)))
                .hasStatus(HttpStatus.OK);
    }

    private void edit(String name, String description, String price, String note) {
        assertThat(ania.client().put("/api/me/items/" + item, """
                {"name":"%s","priority":"NICE_TO_HAVE","description":"%s","note":"%s","price":%s,"currency":"PLN",
                 "url":"https://sklep.example/p/1"}""".formatted(name, description, note, price)))
                .hasStatus(HttpStatus.OK);
    }

    private static String status(Person viewer, long list) {
        return JsonPath.read(body(viewer.client().get("/api/shared/lists/" + list)), "$.items[0].reservation.status");
    }

    private static Object mine(Person giver, String path) {
        return JsonPath.read(body(giver.client().get("/api/reservations")), path);
    }

    private static Object ended(Person giver, String field) {
        return mine(giver, "$.ended[0].reservations[0]." + field);
    }

    private static LocalDate dueDate(Person giver) {
        return LocalDate.parse((String) mine(giver, "$.active[0].reservations[0].dueDate"));
    }

    /** Everything about reservations: without the emails that confirm the account and announce a shared list. */
    private List<MimeMessage> mailTo(Person person) {
        return deliverMailTo(person.email()).stream()
                .filter(mail -> !Mails.subject(mail).contains("potwierdź swój adres"))
                .filter(mail -> !Mails.subject(mail).contains("nowa lista"))
                .filter(mail -> !Mails.subject(mail).contains("new list"))
                .toList();
    }

    private List<String> subjects(Person person) {
        return mailTo(person).stream().map(Mails::subject).toList();
    }

    private MimeMessage onlyMail(Person person) {
        List<MimeMessage> mails = mailTo(person);
        assertThat(mails).hasSize(1);
        return mails.getFirst();
    }

    private static String replyTo(MimeMessage mail) {
        try {
            return mail.getReplyTo()[0].toString();
        } catch (jakarta.mail.MessagingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertCode(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status);
        assertThat((String) JsonPath.read(body(result), "$.code")).isEqualTo(code);
    }
}
