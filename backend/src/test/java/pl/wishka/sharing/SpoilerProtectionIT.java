package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import pl.wishka.common.error.ErrorTestController;
import pl.wishka.reservation.application.DueDateService;
import pl.wishka.support.Mails;
import pl.wishka.support.TestBrowser;

/**
 * Golden rule 1, layer 2 (plan § Spoiler protection): what the owner can read must not change when someone reserves.
 * The list of owner-readable endpoints comes from Spring, so a new endpoint without a spoiler check fails here.
 *
 * <p>Layer 3 is checked here too: nothing givers do may put anything into the owner's outbox. (The guard itself throws
 * in tests, see {@code app.notifications.fail-on-spoiler}.)
 */
class SpoilerProtectionIT extends SharingFixture {

    /** JSON keys no owner response may contain. */
    private static final Pattern FORBIDDEN_KEY =
            Pattern.compile("\"(reserv|conflict|giver|taken|dueAt)[A-Za-z]*\"\\s*:", Pattern.CASE_INSENSITIVE);

    /** Owner-readable endpoints that can't carry anything about an item, each with the reason. */
    private static final Map<String, String> NOT_ABOUT_ITEMS = Map.of(
            "/api/public/ping", "health check, static text",
            "/api/public/early-access/config", "configuration of the sign-up page",
            "/api/public/auth/config", "which login methods are on",
            "/api/public/invitations/{token}", "circle name, inviter and status only");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @Autowired
    DueDateService dueDates;

    @Test
    void whatTheOwnerReadsDoesNotDependOnReservations() {
        Person ania = person("Ania");
        Person tomek = person("ZZ_CANARY_RESERVER");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
        Person kasia = person("Kasia");
        join(family, kasia);
        long birthday = list(ania, "Urodziny");
        long christmas = list(ania, "Gwiazdka");
        long item = itemOn(ania, birthday, "Puzzle");
        ania.client().post("/api/me/wishlists/" + christmas + "/items/" + item);
        share(ania, birthday, family);
        String token = shareToken(ania, birthday);

        Map<String, String> ownerReads = new LinkedHashMap<>();
        ownerReads.put("/api/me", "/api/me");
        ownerReads.put("/api/me/items", "/api/me/items");
        ownerReads.put("/api/me/items/{id}", "/api/me/items/" + item);
        ownerReads.put("/api/me/wishlists", "/api/me/wishlists");
        ownerReads.put("/api/me/wishlists/{id}", "/api/me/wishlists/" + birthday);
        ownerReads.put("/api/me/wishlists/{id}/shares", "/api/me/wishlists/" + birthday + "/shares");
        ownerReads.put("/api/me/circles", "/api/me/circles");
        ownerReads.put("/api/me/circles/{id}", "/api/me/circles/" + family);
        ownerReads.put("/api/me/circles/{id}/members", "/api/me/circles/" + family + "/members");
        ownerReads.put("/api/me/notification-preferences", "/api/me/notification-preferences");
        ownerReads.put("/api/notifications", "/api/notifications");
        ownerReads.put("/api/notifications/unread-count", "/api/notifications/unread-count");
        ownerReads.put("/api/public/lists/{token}", "/api/public/lists/" + token);

        assertThat(ownerReadableEndpoints())
                .as("every endpoint the owner can read is checked here or listed in NOT_ABOUT_ITEMS with a reason")
                .isSubsetOf(union(ownerReads.keySet(), NOT_ABOUT_ITEMS.keySet()));

        TestBrowser browser = new TestBrowser();
        browser.register(jdbc, userId(ania), 201);
        dispatcher.dispatchDue();
        Map<String, String> before = read(ania, ownerReads);
        int outboxBefore = outboxEventsFor(ania.email());
        everythingGiversCanDo(tomek, kasia, birthday, item, token).forEach((what, action) -> {
            action.run();
            dispatcher.dispatchDue();
            assertThat(read(ania, ownerReads)).as("after: " + what).isEqualTo(before);
        });
        assertThat(outboxEventsFor(ania.email())).isEqualTo(outboxBefore);
        assertThat(browser.received()).as("push to the owner").isEmpty();
        assertThat(body(tomek.client().get("/api/notifications")))
                .as("the reserver does get them")
                .contains("RESERVATION_CONFIRMED", "RESERVATION_CONFLICT_REQUEST", "RESERVATION_EXPIRED");

        Map<String, String> after = read(ania, ownerReads);
        after.forEach((endpoint, body) -> assertThat(FORBIDDEN_KEY.matcher(body).find())
                .as(endpoint + ": " + body)
                .isFalse());
        // The circle page names its members; nothing about items may name the giver.
        after.entrySet().stream()
                .filter(entry -> !entry.getKey().startsWith("/api/me/circles"))
                .forEach(entry -> assertThat(entry.getValue())
                        .as(entry.getKey())
                        .doesNotContain("ZZ_CANARY_RESERVER")
                        .doesNotContain(tomek.email()));
    }

    /**
     * What the owner does to a reserved item must look exactly like doing it to a free one: same status codes, same
     * bodies (apart from ids, names and times), no "this item is reserved" errors.
     */
    @Test
    void whatTheOwnerDoesLooksTheSameForReservedAndFreeItems() {
        Person ania = person("Ania");
        Person tomek = person("ZZ_CANARY_RESERVER");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
        long list = list(ania, "Urodziny");
        share(ania, list, family);
        int outboxBefore = outboxEventsFor(ania.email());

        List<String> free = everythingTheOwnerDoes(ania, itemOn(ania, list, "Puzzle"), list, () -> {});
        long item = itemOn(ania, list, "Puzzle");
        List<String> reserved = everythingTheOwnerDoes(ania, item, list, () -> reserve(tomek, list, item));

        assertThat(reserved).isEqualTo(free);
        assertThat(String.join("", reserved)).doesNotContain("ZZ_CANARY_RESERVER");
        assertThat(outboxEventsFor(ania.email())).isEqualTo(outboxBefore);
        assertThat(deliverMailTo(ania.email()))
                .extracting(Mails::subject)
                .noneMatch(subject -> subject.toLowerCase(Locale.ROOT).contains("rezerw"));
    }

    private static List<String> everythingTheOwnerDoes(Person owner, long item, long list, Runnable reserve) {
        String uri = "/api/me/items/" + item;
        List<String> answers = new ArrayList<>();
        reserve.run();
        answers.add(answer(owner.client().put(uri, """
                {"name":"Puzzle 2000","priority":"MUST_HAVE","price":99,"currency":"PLN"}""")));
        for (String status : List.of("RECEIVED_AS_GIFT", "ACTIVE", "BOUGHT_BY_OWNER", "ACTIVE")) {
            answers.add(answer(owner.client().patch(uri + "/status", "{\"status\":\"%s\"}".formatted(status))));
        }
        reserve.run();
        answers.add(answer(owner.client().delete("/api/me/wishlists/" + list + "/items/" + item)));
        answers.add(answer(owner.client().patch(uri + "/status", "{\"status\":\"DELETED\"}")));
        answers.add(answer(owner.client().get(uri)));
        return answers;
    }

    private static String answer(MvcTestResult result) {
        return result.getResponse().getStatus()
                + " "
                + body(result)
                        .replaceAll("\"id\":\\d+", "\"id\":0")
                        .replaceAll("\\d{4}-\\d{2}-\\d{2}T[0-9:.]+Z", "TIME");
    }

    private static long reserve(Person giver, long list, long item) {
        return created(giver.client().post("/api/shared/lists/" + list + "/items/" + item + "/reservation", "{}"));
    }

    /** Every reservation-side change there is, one after another. */
    private Map<String, Runnable> everythingGiversCanDo(
            Person giver, Person other, long list, long item, String token) {
        String byLink = "/api/lists/" + token + "/items/" + item;
        AtomicLong id = new AtomicLong();
        Map<String, Runnable> actions = new LinkedHashMap<>();
        actions.put("looking", () -> {
            assertThat(giver.client().get("/api/shared/lists")).hasStatus(HttpStatus.OK);
            assertThat(giver.client().get("/api/shared/lists/" + list)).hasStatus(HttpStatus.OK);
            assertThat(giver.client().get("/api/public/lists/" + token)).hasStatus(HttpStatus.OK);
        });
        actions.put("reserved through the circle", () -> id.set(reserve(giver, list, item)));
        actions.put(
                "asked the reserver",
                () -> assertThat(other.client()
                                .post("/api/shared/lists/" + list + "/items/" + item + "/conflict-request", "{}"))
                        .hasStatus(HttpStatus.NO_CONTENT));
        actions.put(
                "changed the due date",
                () -> assertThat(giver.client()
                                .patch(
                                        "/api/reservations/" + id.get(),
                                        "{\"dueDate\":\"%s\"}"
                                                .formatted(LocalDate.now().plusDays(20))))
                        .hasStatus(HttpStatus.NO_CONTENT));
        actions.put(
                "cancelled",
                () -> assertThat(giver.client().delete("/api/reservations/" + id.get()))
                        .hasStatus(HttpStatus.NO_CONTENT));
        actions.put(
                "reserved through the link", () -> id.set(created(giver.client().post(byLink + "/reservation", "{}"))));
        actions.put("reminded", () -> {
            jdbc.update("update reservations set remind_at = now() - interval '1 minute' where id = ?", id.get());
            assertThat(dueDates.remindDueSoon()).isPositive();
        });
        actions.put("expired", () -> {
            jdbc.update("update reservations set due_at = now() - interval '1 minute' where id = ?", id.get());
            assertThat(dueDates.expireOverdue()).isPositive();
        });
        actions.put("bought", () -> {
            id.set(reserve(giver, list, item));
            assertThat(giver.client().post("/api/reservations/" + id.get() + "/fulfilled"))
                    .hasStatus(HttpStatus.NO_CONTENT);
        });
        return actions;
    }

    private static Map<String, String> read(Person owner, Map<String, String> endpoints) {
        Map<String, String> bodies = new LinkedHashMap<>();
        endpoints.forEach((endpoint, uri) -> {
            MvcTestResult result = owner.client().get(uri);
            assertThat(result).as(endpoint).hasStatus(HttpStatus.OK);
            bodies.put(endpoint, body(result));
        });
        return bodies;
    }

    /** GET endpoints under {@code /api/me}, {@code /api/public} and {@code /api/notifications}. */
    private Set<String> ownerReadableEndpoints() {
        return mappings.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getValue().getBeanType() != ErrorTestController.class) // test code only
                .map(Map.Entry::getKey)
                .filter(info -> info.getMethodsCondition().getMethods().isEmpty()
                        || info.getMethodsCondition().getMethods().contains(RequestMethod.GET))
                .flatMap(info -> info.getPatternValues().stream())
                .filter(path -> path.matches("/api/(me|public|notifications)(/.*)?"))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new TreeSet<>(a);
        all.addAll(b);
        return all;
    }
}
