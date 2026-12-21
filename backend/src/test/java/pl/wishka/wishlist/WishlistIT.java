package pl.wishka.wishlist;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.TestClient;

class WishlistIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "kot-w-butach-27";

    @Test
    void ownerCreatesEditsAndListsWishlists() {
        TestClient owner = verifiedOwner();

        MvcTestResult created = owner.post("/api/me/wishlists", """
                {"name":"  Urodziny 2027  ","occasion":"BIRTHDAY","occasionLabel":"  ","occasionDate":"2027-03-14"}""");
        assertThat(created)
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Urodziny 2027"))
                .hasPathSatisfying("$.occasion", v -> assertThat(v).isEqualTo("BIRTHDAY"))
                .hasPathSatisfying("$.occasionLabel", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.occasionDate", v -> assertThat(v).isEqualTo("2027-03-14"))
                .hasPathSatisfying("$.items.length()", v -> assertThat(v).isEqualTo(0))
                .hasPathSatisfying("$.shareLink", v -> assertThat(v).isNull());
        long id = idOf(created);

        assertThat(owner.put("/api/me/wishlists/" + id, """
                {"name":"Zjazd rodzinny","occasion":"OTHER","occasionLabel":"Zjazd"}"""))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Zjazd rodzinny"))
                .hasPathSatisfying("$.occasionLabel", v -> assertThat(v).isEqualTo("Zjazd"))
                .hasPathSatisfying("$.occasionDate", v -> assertThat(v).isNull());

        long item = item(owner, "Kubek");
        owner.post("/api/me/wishlists/" + id + "/items/" + item);
        owner.post("/api/me/wishlists", "{\"name\":\"Bez okazji\"}");

        assertThat(owner.get("/api/me/wishlists"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.wishlists.length()", v -> assertThat(v).isEqualTo(2))
                .hasPathSatisfying("$.wishlists[0].name", v -> assertThat(v).isEqualTo("Bez okazji"))
                .hasPathSatisfying("$.wishlists[0].occasion", v -> assertThat(v).isNull())
                .hasPathSatisfying(
                        "$.wishlists[1].itemCount", v -> assertThat(v).isEqualTo(1));
    }

    @Test
    void invalidListIsRejected() {
        TestClient owner = verifiedOwner();

        assertThat(owner.post("/api/me/wishlists", "{\"name\":\"  \"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("VALIDATION_FAILED"));
        assertThat(owner.post("/api/me/wishlists", "{\"name\":\"Lista\",\"occasion\":\"EASTER\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(client().get("/api/me/wishlists")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void itemsAreAddedOrderedAndRemoved() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Święta");
        long a = item(owner, "A");
        long b = item(owner, "B");
        long c = item(owner, "C");

        owner.post("/api/me/wishlists/" + list + "/items/" + a);
        owner.post("/api/me/wishlists/" + list + "/items/" + b);
        assertThat(names(owner.post("/api/me/wishlists/" + list + "/items/" + a)))
                .containsExactly("A", "B");

        assertThat(names(owner.put(
                        "/api/me/wishlists/" + list + "/items", "{\"itemIds\":[%d,%d,%d]}".formatted(c, a, b))))
                .containsExactly("C", "A", "B");
        assertThat(names(owner.put("/api/me/wishlists/" + list + "/items", "{\"itemIds\":[%d,%d]}".formatted(b, c))))
                .containsExactly("B", "C");

        assertThat(names(owner.delete("/api/me/wishlists/" + list + "/items/" + b)))
                .containsExactly("C");
        assertThat(names(owner.delete("/api/me/wishlists/" + list + "/items/" + b)))
                .containsExactly("C");
        assertThat(owner.get("/api/me/items/" + b)).hasStatus(HttpStatus.OK);
    }

    @Test
    void anItemOnSeveralListsIsEditedOnce() {
        TestClient owner = verifiedOwner();
        long first = list(owner, "Urodziny");
        long second = list(owner, "Imieniny");
        long item = item(owner, "Książka");
        owner.post("/api/me/wishlists/" + first + "/items/" + item);
        owner.post("/api/me/wishlists/" + second + "/items/" + item);

        owner.put("/api/me/items/" + item, "{\"name\":\"Książka, tom 2\",\"priority\":\"MUST_HAVE\"}");

        assertThat(names(owner.get("/api/me/wishlists/" + first))).containsExactly("Książka, tom 2");
        assertThat(names(owner.get("/api/me/wishlists/" + second))).containsExactly("Książka, tom 2");
    }

    @Test
    void archivedItemsAreHiddenAndComeBackWhenRestored() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Urodziny");
        long kept = item(owner, "Rower");
        long archived = item(owner, "Kask");
        owner.put("/api/me/wishlists/" + list + "/items", "{\"itemIds\":[%d,%d]}".formatted(kept, archived));

        owner.patch("/api/me/items/" + archived + "/status", "{\"status\":\"BOUGHT_BY_OWNER\"}");
        assertThat(names(owner.get("/api/me/wishlists/" + list))).containsExactly("Rower");
        assertThat(owner.get("/api/me/wishlists"))
                .bodyJson()
                .hasPathSatisfying(
                        "$.wishlists[0].itemCount", v -> assertThat(v).isEqualTo(1));

        // Reordering the visible items doesn't drop the hidden one
        owner.put("/api/me/wishlists/" + list + "/items", "{\"itemIds\":[%d]}".formatted(kept));
        assertThat(owner.post("/api/me/wishlists/" + list + "/items/" + archived))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ITEM_NOT_ACTIVE"));

        owner.patch("/api/me/items/" + archived + "/status", "{\"status\":\"ACTIVE\"}");
        assertThat(names(owner.get("/api/me/wishlists/" + list))).containsExactly("Rower", "Kask");
    }

    @Test
    void deletingAListKeepsItsItems() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Do usunięcia");
        long item = item(owner, "Lampka");
        owner.post("/api/me/wishlists/" + list + "/items/" + item);

        assertThat(owner.delete("/api/me/wishlists/" + list)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(owner.get("/api/me/wishlists/" + list))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("WISHLIST_NOT_FOUND"));
        assertThat(owner.get("/api/me/items/" + item))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("ACTIVE"));
    }

    @Test
    void anotherUsersListAndItemsDoNotExist() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Moja");
        long item = item(owner, "Mój kubek");
        TestClient stranger = verifiedOwner();
        long strangersList = list(stranger, "Cudza");

        for (MvcTestResult result : List.of(
                stranger.get("/api/me/wishlists/" + list),
                stranger.put("/api/me/wishlists/" + list, "{\"name\":\"Przejęta\"}"),
                stranger.delete("/api/me/wishlists/" + list),
                stranger.put("/api/me/wishlists/" + list + "/items", "{\"itemIds\":[]}"),
                stranger.post("/api/me/wishlists/" + list + "/items/" + item),
                stranger.delete("/api/me/wishlists/" + list + "/items/" + item),
                stranger.post("/api/me/wishlists/" + list + "/share-link"),
                stranger.delete("/api/me/wishlists/" + list + "/share-link"))) {
            assertThat(result)
                    .hasStatus(HttpStatus.NOT_FOUND)
                    .bodyJson()
                    .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("WISHLIST_NOT_FOUND"));
        }
        // Someone else's item can't be put on your own list
        for (MvcTestResult result : List.of(
                stranger.post("/api/me/wishlists/" + strangersList + "/items/" + item),
                stranger.put("/api/me/wishlists/" + strangersList + "/items", "{\"itemIds\":[%d]}".formatted(item)))) {
            assertThat(result)
                    .hasStatus(HttpStatus.NOT_FOUND)
                    .bodyJson()
                    .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ITEM_NOT_FOUND"));
        }
        assertThat(names(owner.get("/api/me/wishlists/" + list))).isEmpty();
    }

    @Test
    void shareLinkIsCreatedRegeneratedAndRevoked() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Urodziny");

        MvcTestResult created = owner.post("/api/me/wishlists/" + list + "/share-link");
        assertThat(created).hasStatus(HttpStatus.OK);
        String token = JsonPath.read(body(created), "$.shareLink.token");
        String url = JsonPath.read(body(created), "$.shareLink.url");
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        assertThat(url).isEqualTo("http://wishka.test/l/" + token);
        assertThat(owner.get("/api/me/wishlists"))
                .bodyJson()
                .hasPathSatisfying(
                        "$.wishlists[0].shareLink.token", v -> assertThat(v).isEqualTo(token));

        String regenerated =
                JsonPath.read(body(owner.post("/api/me/wishlists/" + list + "/share-link")), "$.shareLink.token");
        assertThat(regenerated).isNotEqualTo(token);
        assertThat(jdbc.queryForObject("select count(*) from wishlists where share_token = ?", Integer.class, token))
                .isZero();

        assertThat(owner.delete("/api/me/wishlists/" + list + "/share-link"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.shareLink", v -> assertThat(v).isNull());
        assertThat(owner.delete("/api/me/wishlists/" + list + "/share-link")).hasStatus(HttpStatus.OK);
    }

    @Test
    void unverifiedAccountsCanNotShareAndHaveAListLimit() {
        TestClient owner = client().registered(uniqueEmail(), PASSWORD);
        long list = list(owner, "Pierwsza");

        assertThat(owner.post("/api/me/wishlists/" + list + "/share-link"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("EMAIL_NOT_VERIFIED"));

        for (int i = 2; i <= 5; i++) {
            list(owner, "Lista " + i);
        }
        assertThat(owner.post("/api/me/wishlists", "{\"name\":\"Szósta\"}"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("WISHLIST_LIMIT_REACHED"))
                .hasPathSatisfying("$.params.max", v -> assertThat(v).isEqualTo(5));
    }

    // --- spoiler protection baseline (golden rule 1) ----------------------------------------------------------------

    /**
     * Every owner-facing list endpoint is checked for anything reservation-like. Trivially true before Phase 6; it is
     * the guard that must keep passing once reservations exist.
     */
    @Test
    void ownerWishlistResponsesContainNoReservationData() {
        TestClient owner = verifiedOwner();
        long list = list(owner, "Prezenty");
        long item = item(owner, "Prezent");

        List<MvcTestResult> responses = List.of(
                owner.post("/api/me/wishlists/" + list + "/items/" + item),
                owner.put("/api/me/wishlists/" + list + "/items", "{\"itemIds\":[%d]}".formatted(item)),
                owner.post("/api/me/wishlists/" + list + "/share-link"),
                owner.get("/api/me/wishlists"),
                owner.get("/api/me/wishlists/" + list),
                owner.put("/api/me/wishlists/" + list, "{\"name\":\"Prezenty 2\"}"),
                owner.delete("/api/me/wishlists/" + list + "/share-link"),
                owner.delete("/api/me/wishlists/" + list + "/items/" + item));
        for (MvcTestResult response : responses) {
            assertThat(response).hasStatus(HttpStatus.OK);
            assertThat(body(response).toLowerCase())
                    .doesNotContain("reserv")
                    .doesNotContain("rezerw")
                    .doesNotContain("giver")
                    .doesNotContain("taken");
        }

        owner.post("/api/me/wishlists/" + list + "/items/" + item);
        owner.post("/api/me/wishlists/" + list + "/share-link");
        String detail = body(owner.get("/api/me/wishlists/" + list));
        Map<String, Object> wishlist = JsonPath.read(detail, "$");
        assertThat(wishlist.keySet())
                .containsExactlyInAnyOrder(
                        "id",
                        "name",
                        "occasion",
                        "occasionLabel",
                        "occasionDate",
                        "items",
                        "shareLink",
                        "sharedWith",
                        "createdAt",
                        "updatedAt");
        Map<String, Object> listItem = JsonPath.read(detail, "$.items[0]");
        assertThat(listItem.keySet())
                .containsExactlyInAnyOrder(
                        "id",
                        "name",
                        "url",
                        "imageUrl",
                        "description",
                        "price",
                        "currency",
                        "priority",
                        "note",
                        "status",
                        "statusChangedAt",
                        "createdAt",
                        "updatedAt");
        Map<String, Object> shareLink = JsonPath.read(detail, "$.shareLink");
        assertThat(shareLink.keySet()).containsExactlyInAnyOrder("token", "url", "createdAt");
        Map<String, Object> summary = JsonPath.read(body(owner.get("/api/me/wishlists")), "$.wishlists[0]");
        assertThat(summary.keySet())
                .containsExactlyInAnyOrder(
                        "id",
                        "name",
                        "occasion",
                        "occasionLabel",
                        "occasionDate",
                        "itemCount",
                        "shareLink",
                        "sharedWith",
                        "createdAt",
                        "updatedAt");
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private TestClient verifiedOwner() {
        String email = uniqueEmail();
        TestClient owner = client().registered(email, PASSWORD);
        verifyEmail(email);
        return owner;
    }

    private static long list(TestClient owner, String name) {
        MvcTestResult result = owner.post("/api/me/wishlists", "{\"name\":\"%s\"}".formatted(name));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return idOf(result);
    }

    private static long item(TestClient owner, String name) {
        MvcTestResult result =
                owner.post("/api/me/items", "{\"name\":\"%s\",\"priority\":\"NICE_TO_HAVE\"}".formatted(name));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return idOf(result);
    }

    private static List<String> names(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return JsonPath.read(body(result), "$.items[*].name");
    }

    private static long idOf(MvcTestResult result) {
        Number id = JsonPath.read(body(result), "$.id");
        return id.longValue();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
