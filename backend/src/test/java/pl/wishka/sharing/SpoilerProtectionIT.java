package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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

/**
 * Golden rule 1, layer 2 (plan § Spoiler protection): what the owner can read must not change when someone reserves.
 * The list of owner-readable endpoints comes from Spring, so a new endpoint without a spoiler check fails here.
 *
 * <p>Phase 6 fills in {@link #everythingGiversCanDo}; until then nothing can be reserved.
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

    @Test
    void whatTheOwnerReadsDoesNotDependOnReservations() {
        Person ania = person("Ania");
        Person tomek = person("ZZ_CANARY_RESERVER");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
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
        ownerReads.put("/api/public/lists/{token}", "/api/public/lists/" + token);

        assertThat(ownerReadableEndpoints())
                .as("every endpoint the owner can read is checked here or listed in NOT_ABOUT_ITEMS with a reason")
                .isSubsetOf(union(ownerReads.keySet(), NOT_ABOUT_ITEMS.keySet()));

        Map<String, String> before = read(ania, ownerReads);
        everythingGiversCanDo(tomek, birthday, token);
        Map<String, String> after = read(ania, ownerReads);

        assertThat(after).isEqualTo(before);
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

    /** Phase 6 adds: reserve, cancel, expiry, fulfilled, conflict request. */
    private static void everythingGiversCanDo(Person giver, long list, String token) {
        assertThat(giver.client().get("/api/shared/lists")).hasStatus(HttpStatus.OK);
        assertThat(giver.client().get("/api/shared/lists/" + list)).hasStatus(HttpStatus.OK);
        assertThat(giver.client().get("/api/public/lists/" + token)).hasStatus(HttpStatus.OK);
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
