package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class SharingIT extends SharingFixture {

    // --- owner: choosing circles ------------------------------------------------------------------------------------

    @Test
    void ownerChoosesWhichCirclesSeeAList() {
        Person ania = person("Ania");
        long list = list(ania, "Urodziny");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Przyjaciele");
        join(family, person("Tomek"));

        String before = body(ania.client().get("/api/me/wishlists/" + list + "/shares"));
        assertThat((List<?>) JsonPath.read(before, "$.circles[*].name"))
                .asList()
                .containsExactly("Rodzina", "Przyjaciele");
        assertThat((List<?>) JsonPath.read(before, "$.circles[*].memberCount"))
                .asList()
                .containsExactly(1, 0);
        assertThat((List<?>) JsonPath.read(before, "$.circles[*].shared"))
                .asList()
                .containsExactly(false, false);

        assertThat(sharedFlags(share(ania, list, family, friends))).containsExactly(true, true);
        assertThat(sharedFlags(share(ania, list, friends))).containsExactly(false, true);

        // The owner's own list views say who sees the list
        List<String> onDetail =
                JsonPath.read(body(ania.client().get("/api/me/wishlists/" + list)), "$.sharedWith[*].name");
        assertThat(onDetail).containsExactly("Przyjaciele");
        List<String> onOverview =
                JsonPath.read(body(ania.client().get("/api/me/wishlists")), "$.wishlists[0].sharedWith[*].name");
        assertThat(onOverview).containsExactly("Przyjaciele");

        assertThat(sharedFlags(share(ania, list))).containsExactly(false, false);
    }

    @Test
    void onlyOwnListsAndOwnCirclesCanBeShared() {
        Person ania = person("Ania");
        Person obcy = person("Obcy");
        long list = list(ania, "Urodziny");
        long strangersCircle = circle(obcy, "Cudzy krąg");

        assertCode(share(ania, list, strangersCircle), HttpStatus.NOT_FOUND, "CIRCLE_NOT_FOUND");
        assertCode(share(obcy, list, strangersCircle), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertCode(
                obcy.client().get("/api/me/wishlists/" + list + "/shares"), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertThat(client().get("/api/me/wishlists/" + list + "/shares")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(ania.client().put("/api/me/wishlists/" + list + "/shares", "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void sharingNeedsAConfirmedEmail() {
        Person ania = unverified("Ania");
        long list = list(ania, "Urodziny");
        long family = circle(ania, "Rodzina");

        assertCode(share(ania, list, family), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
        assertThat(share(ania, list)).hasStatus(HttpStatus.OK);
    }

    // --- giver: access matrix ---------------------------------------------------------------------------------------

    @Test
    void onlyMembersOfACircleTheListIsSharedWithSeeIt() {
        Person ania = person("Ania");
        Person member = person("Tomek");
        Person otherCircleMember = person("Kasia");
        Person stranger = person("Obcy");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Przyjaciele");
        join(family, member);
        join(friends, otherCircleMember);
        long shared = list(ania, "Urodziny");
        long unshared = list(ania, "Tajna");
        itemOn(ania, shared, "Puzzle");
        share(ania, shared, family);

        assertThat(member.client().get("/api/shared/lists/" + shared)).hasStatus(HttpStatus.OK);
        for (MvcTestResult refused : List.of(
                member.client().get("/api/shared/lists/" + unshared),
                otherCircleMember.client().get("/api/shared/lists/" + shared),
                stranger.client().get("/api/shared/lists/" + shared),
                ania.client().get("/api/shared/lists/" + shared), // the owner never gets a giver view of their own list
                member.client().get("/api/shared/lists/999999999"))) {
            assertCode(refused, HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        }
        assertThat(client().get("/api/shared/lists/" + shared)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client().get("/api/shared/lists")).hasStatus(HttpStatus.UNAUTHORIZED);

        assertThat(sharedListNames(member)).containsExactly("Urodziny");
        assertThat(sharedListNames(otherCircleMember)).isEmpty();
        assertThat(sharedListNames(stranger)).isEmpty();
        assertThat(sharedListNames(ania)).isEmpty();
    }

    /** Golden rule 2: being in someone's circle gives them nothing of yours. */
    @Test
    void sharingIsOneDirectional() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
        long tomeksList = list(tomek, "Lista Tomka");

        assertCode(ania.client().get("/api/shared/lists/" + tomeksList), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertCode(share(tomek, tomeksList, family), HttpStatus.NOT_FOUND, "CIRCLE_NOT_FOUND");
    }

    @Test
    void takingAwayAShareAMemberOrACircleEndsAccessAtOnce() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Przyjaciele");
        join(family, tomek);
        join(friends, tomek);
        long list = list(ania, "Urodziny");
        String uri = "/api/shared/lists/" + list;

        // Through two circles: losing one keeps the access
        share(ania, list, family, friends);
        share(ania, list, friends);
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.OK);
        share(ania, list);
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.NOT_FOUND);

        share(ania, list, family);
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.OK);
        ania.client().delete("/api/me/circles/" + family + "/members/" + userId(tomek));
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.NOT_FOUND);

        share(ania, list, friends);
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.OK);
        assertThat(ania.client().delete("/api/me/circles/" + friends)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(tomek.client().get(uri)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("select count(*) from list_shares where wishlist_id = ?", Integer.class, list))
                .isZero();
    }

    @Test
    void aSharedListCanBeDeleted() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
        long list = list(ania, "Urodziny");
        itemOn(ania, list, "Puzzle");
        share(ania, list, family);

        assertThat(ania.client().delete("/api/me/wishlists/" + list)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(sharedListNames(tomek)).isEmpty();
    }

    // --- giver: content ---------------------------------------------------------------------------------------------

    @Test
    void sharedListsAreGroupedByPersonWithTheCirclesTheyComeFrom() {
        Person tomek = person("Tomek");
        Person zofia = person("Zofia");
        Person ania = person("Ania");
        long family = circle(ania, "Rodzina");
        long friends = circle(ania, "Przyjaciele");
        long grandchildren = circle(zofia, "Wnuki");
        List.of(family, friends, grandchildren).forEach(circle -> join(circle, tomek));
        long birthday = list(ania, "Urodziny");
        long christmas = list(ania, "Gwiazdka");
        long nameDay = list(zofia, "Imieniny");
        itemOn(ania, birthday, "Puzzle");
        long archived = itemOn(ania, birthday, "Kask");
        ania.client().patch("/api/me/items/" + archived + "/status", "{\"status\":\"BOUGHT_BY_OWNER\"}");
        share(ania, birthday, family, friends); // in both circles, still listed once
        share(ania, christmas, family);
        share(zofia, nameDay, grandchildren);

        String json = body(tomek.client().get("/api/shared/lists"));

        assertThat((List<String>) JsonPath.<List<String>>read(json, "$.owners[*].displayName"))
                .containsExactly("Ania", "Zofia");
        assertThat((List<String>) JsonPath.<List<String>>read(json, "$.owners[0].circles"))
                .containsExactly("Rodzina", "Przyjaciele");
        assertThat((List<String>) JsonPath.<List<String>>read(json, "$.owners[0].lists[*].name"))
                .containsExactly("Gwiazdka", "Urodziny");
        assertThat((List<Integer>) JsonPath.<List<Integer>>read(json, "$.owners[0].lists[*].itemCount"))
                .containsExactly(0, 1);
    }

    @Test
    void giversSeeActiveItemsInTheOwnersOrderWithoutPrivateData() {
        Person ania = person("Ania");
        Person tomek = person("Tomek");
        long family = circle(ania, "Rodzina");
        join(family, tomek);
        long list = list(ania, "Urodziny");
        long first = itemOn(ania, list, "Puzzle");
        long second = itemOn(ania, list, "Kubek");
        long archived = itemOn(ania, list, "Kask");
        ania.client()
                .put(
                        "/api/me/wishlists/" + list + "/items",
                        "{\"itemIds\":[%d,%d,%d]}".formatted(second, archived, first));
        ania.client().patch("/api/me/items/" + archived + "/status", "{\"status\":\"DELETED\"}");
        share(ania, list, family);

        String json = body(tomek.client().get("/api/shared/lists/" + list));

        assertThat(JsonPath.<String>read(json, "$.ownerName")).isEqualTo("Ania");
        assertThat(JsonPath.<List<String>>read(json, "$.items[*].name")).containsExactly("Kubek", "Puzzle");
        assertThat(JsonPath.<Map<String, Object>>read(json, "$.items[0]").keySet())
                .containsExactlyInAnyOrder(
                        "id", "name", "url", "imageUrl", "description", "price", "currency", "priority", "reservation");
        assertThat(JsonPath.<Map<String, Object>>read(json, "$.items[0].reservation"))
                .containsEntry("status", "AVAILABLE")
                .containsEntry("dueAt", null)
                .hasSize(2);
        assertThat(json).doesNotContain("PRYWATNA-NOTATKA").doesNotContain(ania.email());
    }

    // --- public link ------------------------------------------------------------------------------------------------

    @Test
    void anyoneWithTheLinkSeesAReadOnlyList() {
        Person ania = person("Ania");
        long list = list(ania, "Urodziny");
        itemOn(ania, list, "Puzzle");
        String uri = "/api/public/lists/" + shareToken(ania, list);

        for (MvcTestResult result :
                List.of(client().get(uri), person("Obcy").client().get(uri))) {
            assertThat(result).hasStatus(HttpStatus.OK);
            String json = body(result);
            assertThat(JsonPath.<Map<String, Object>>read(json, "$").keySet())
                    .containsExactlyInAnyOrder(
                            "viewerIsOwner", "name", "ownerName", "occasion", "occasionLabel", "occasionDate", "items");
            assertThat(JsonPath.<Boolean>read(json, "$.viewerIsOwner")).isFalse();
            assertThat(JsonPath.<Map<String, Object>>read(json, "$.items[0]").keySet())
                    .containsExactlyInAnyOrder(
                            "id",
                            "name",
                            "url",
                            "imageUrl",
                            "description",
                            "price",
                            "currency",
                            "priority",
                            "reserved",
                            "reservedByYou");
            assertThat(json).doesNotContain("PRYWATNA-NOTATKA").doesNotContain(ania.email());
        }
    }

    @Test
    void aReplacedOrRevokedLinkStopsWorking() {
        Person ania = person("Ania");
        long list = list(ania, "Urodziny");
        String first = shareToken(ania, list);
        String second = shareToken(ania, list);

        assertCode(client().get("/api/public/lists/" + first), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertThat(client().get("/api/public/lists/" + second)).hasStatus(HttpStatus.OK);

        ania.client().delete("/api/me/wishlists/" + list + "/share-link");
        assertCode(client().get("/api/public/lists/" + second), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
        assertCode(ania.client().get("/api/public/lists/" + second), HttpStatus.NOT_FOUND, "WISHLIST_NOT_FOUND");
    }

    @Test
    void theOwnerOpeningTheirOwnLinkGetsExactlyTheOwnerView() {
        Person ania = person("Ania");
        long list = list(ania, "Urodziny");
        itemOn(ania, list, "Puzzle");
        String token = shareToken(ania, list);

        String json = body(ania.client().get("/api/public/lists/" + token));

        assertThat(JsonPath.<Boolean>read(json, "$.viewerIsOwner")).isTrue();
        assertThat(JsonPath.<Map<String, Object>>read(json, "$.list"))
                .isEqualTo(
                        JsonPath.<Map<String, Object>>read(body(ania.client().get("/api/me/wishlists/" + list)), "$"));
        assertThat(json.toLowerCase()).doesNotContain("reserv");
    }

    @Test
    void registeringFromAPublicListReturnsThereAfterConfirming() {
        String token = "a".repeat(43);
        String email = uniqueEmail();

        assertThat(client().post("/api/auth/register", """
                {"email":"%s","password":"%s","displayName":"Tomek","acceptPrivacyPolicy":true,"locale":"pl",
                 "returnPath":"/l/%s"}""".formatted(email, PASSWORD, token)))
                .hasStatus(HttpStatus.CREATED);

        assertThat(pl.wishka.support.Mails.text(deliverMailTo(email).getFirst()))
                .contains("next=/l/" + token);
    }

    // --- helpers ----------------------------------------------------------------------------------------------------

    private static List<Boolean> sharedFlags(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return JsonPath.read(body(result), "$.circles[*].shared");
    }

    private static List<String> sharedListNames(Person viewer) {
        return JsonPath.read(body(viewer.client().get("/api/shared/lists")), "$.owners[*].lists[*].name");
    }

    private static void assertCode(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result)
                .hasStatus(status)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo(code));
    }
}
