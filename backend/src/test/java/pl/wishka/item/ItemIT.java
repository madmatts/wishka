package pl.wishka.item;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.common.config.AppProperties;
import pl.wishka.item.application.ImageService;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.TestClient;

class ItemIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "kot-w-butach-27";

    @Autowired
    AppProperties app;

    @Autowired
    ImageService imageService;

    @Test
    void ownerAddsEditsAndListsItems() {
        TestClient owner = verifiedOwner();

        MvcTestResult created = owner.post("/api/me/items", """
                {"name":"  Kubek  ","url":"https://shop.example/kubek","price":49.9,"currency":"PLN",
                 "priority":"MUST_HAVE","description":"Biały","note":"Sprawdzić promocję"}""");
        assertThat(created)
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Kubek"))
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("ACTIVE"))
                .hasPathSatisfying("$.note", v -> assertThat(v).isEqualTo("Sprawdzić promocję"));
        long id = idOf(created);

        assertThat(owner.put("/api/me/items/" + id, """
                {"name":"Kubek duży","priority":"NICE_TO_HAVE","price":59.00}"""))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Kubek duży"))
                .hasPathSatisfying("$.url", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.currency", v -> assertThat(v).isEqualTo("PLN"));

        assertThat(owner.get("/api/me/items"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.items.length()", v -> assertThat(v).isEqualTo(1))
                .hasPathSatisfying("$.activeCount", v -> assertThat(v).isEqualTo(1))
                .hasPathSatisfying("$.archiveCount", v -> assertThat(v).isEqualTo(0));
    }

    @Test
    void anotherUsersItemDoesNotExist() {
        TestClient owner = verifiedOwner();
        long id = idOf(owner.post("/api/me/items", "{\"name\":\"Rower\",\"priority\":\"MUST_HAVE\"}"));
        TestClient stranger = verifiedOwner();

        for (MvcTestResult result : List.of(
                stranger.get("/api/me/items/" + id),
                stranger.put("/api/me/items/" + id, "{\"name\":\"Mój\",\"priority\":\"MUST_HAVE\"}"),
                stranger.patch("/api/me/items/" + id + "/status", "{\"status\":\"BOUGHT_BY_OWNER\"}"),
                stranger.delete("/api/me/items/" + id))) {
            assertThat(result)
                    .hasStatus(HttpStatus.NOT_FOUND)
                    .bodyJson()
                    .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ITEM_NOT_FOUND"));
        }
        assertThat(stranger.get("/api/me/items"))
                .bodyJson()
                .hasPathSatisfying("$.items.length()", v -> assertThat(v).isEqualTo(0));
    }

    @Test
    void boughtItemsMoveToTheArchiveAndCanBeRestored() {
        TestClient owner = verifiedOwner();
        long id = idOf(owner.post("/api/me/items", "{\"name\":\"Puzzle\",\"priority\":\"NICE_TO_HAVE\"}"));

        assertThat(owner.patch("/api/me/items/" + id + "/status", "{\"status\":\"BOUGHT_BY_OWNER\"}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("BOUGHT_BY_OWNER"));
        assertThat(owner.get("/api/me/items"))
                .bodyJson()
                .hasPathSatisfying("$.items.length()", v -> assertThat(v).isEqualTo(0))
                .hasPathSatisfying("$.archiveCount", v -> assertThat(v).isEqualTo(1));
        assertThat(owner.get("/api/me/items?view=ARCHIVE"))
                .bodyJson()
                .hasPathSatisfying("$.items[0].id", v -> assertThat(v).isEqualTo((int) id));

        assertThat(owner.patch("/api/me/items/" + id + "/status", "{\"status\":\"ACTIVE\"}"))
                .hasStatus(HttpStatus.OK);
        assertThat(owner.get("/api/me/items"))
                .bodyJson()
                .hasPathSatisfying("$.items.length()", v -> assertThat(v).isEqualTo(1));
    }

    @Test
    void deleteIsSoftAndShowsInTheArchive() {
        TestClient owner = verifiedOwner();
        long id = idOf(owner.post("/api/me/items", "{\"name\":\"Kosmetyki\",\"priority\":\"NICE_TO_HAVE\"}"));

        assertThat(owner.delete("/api/me/items/" + id))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.status", v -> assertThat(v).isEqualTo("DELETED"));
        assertThat(owner.get("/api/me/items?view=ARCHIVE"))
                .bodyJson()
                .hasPathSatisfying("$.items[0].status", v -> assertThat(v).isEqualTo("DELETED"));
    }

    @Test
    void unverifiedAccountsCanKeepFiveItems() {
        String email = uniqueEmail();
        TestClient owner = client().registered(email, PASSWORD);
        for (int i = 1; i <= 5; i++) {
            assertThat(owner.post("/api/me/items", "{\"name\":\"Rzecz %d\",\"priority\":\"MUST_HAVE\"}".formatted(i)))
                    .hasStatus(HttpStatus.CREATED);
        }

        assertThat(owner.post("/api/me/items", "{\"name\":\"Szósta\",\"priority\":\"MUST_HAVE\"}"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("ITEM_LIMIT_REACHED"))
                .hasPathSatisfying("$.params.max", m -> assertThat(m).isEqualTo(5));

        verifyEmail(email);
        assertThat(owner.post("/api/me/items", "{\"name\":\"Szósta\",\"priority\":\"MUST_HAVE\"}"))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void invalidItemsAreRejected() {
        TestClient owner = verifiedOwner();

        for (String body : List.of(
                "{\"name\":\"\",\"priority\":\"MUST_HAVE\"}",
                "{\"name\":\"X\"}",
                "{\"name\":\"X\",\"priority\":\"MUST_HAVE\",\"url\":\"javascript:alert(1)\"}",
                "{\"name\":\"X\",\"priority\":\"MUST_HAVE\",\"price\":-1}",
                "{\"name\":\"X\",\"priority\":\"MUST_HAVE\",\"price\":1.999}",
                "{\"name\":\"X\",\"priority\":\"MUST_HAVE\",\"currency\":\"zł\"}",
                "{\"name\":\"%s\",\"priority\":\"MUST_HAVE\"}".formatted("a".repeat(301)))) {
            assertThat(owner.post("/api/me/items", body))
                    .as(body)
                    .hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson()
                    .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("VALIDATION_FAILED"));
        }
    }

    @Test
    void itemEndpointsRequireLogin() {
        assertThat(client().get("/api/me/items")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client().post("/api/me/items", "{\"name\":\"X\",\"priority\":\"MUST_HAVE\"}"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(client().post("/api/me/items/preview", "{\"url\":\"https://x-kom.pl\"}"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // --- photos ----------------------------------------------------------------------------------------------------

    @Test
    void uploadedPhotoIsResizedStoredAsJpegAndServedPublicly() throws IOException {
        TestClient owner = verifiedOwner();

        MvcTestResult uploaded = owner.upload("/api/me/images", "file", "photo.png", "image/png", png(1600, 1200));
        assertThat(uploaded).hasStatus(HttpStatus.CREATED);
        String imageId = JsonPath.read(body(uploaded), "$.id");
        String url = JsonPath.read(body(uploaded), "$.url");
        assertThat(url).isEqualTo("/api/images/" + imageId + ".jpg");

        Path stored = Path.of(app.imageStoragePath()).resolve(imageId + ".jpg");
        assertThat(stored).exists();
        BufferedImage onDisk = ImageIO.read(stored.toFile());
        assertThat(onDisk.getWidth()).isEqualTo(800);

        MvcTestResult served = client().get(url);
        assertThat(served).hasStatus(HttpStatus.OK).hasContentType("image/jpeg");
        assertThat(served.getResponse().getHeader("Cache-Control"))
                .contains("immutable")
                .contains("public");

        MvcTestResult item = owner.post("/api/me/items", """
                {"name":"Z własnym zdjęciem","priority":"MUST_HAVE","imageId":"%s"}""".formatted(imageId));
        assertThat(item)
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .hasPathSatisfying("$.imageUrl", v -> assertThat(v).isEqualTo(url));
    }

    @Test
    void someoneElsesPhotoCannotBeAttached() throws IOException {
        TestClient owner = verifiedOwner();
        String imageId =
                JsonPath.read(body(owner.upload("/api/me/images", "file", "p.png", "image/png", png(50, 50))), "$.id");

        assertThat(verifiedOwner().post("/api/me/items", """
                        {"name":"Cudze zdjęcie","priority":"MUST_HAVE","imageId":"%s"}""".formatted(imageId)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("IMAGE_INVALID"));
    }

    @Test
    void notAPhotoIsRejected() {
        TestClient owner = verifiedOwner();

        assertThat(owner.upload(
                        "/api/me/images",
                        "file",
                        "evil.png",
                        "image/png",
                        "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("IMAGE_INVALID"));
    }

    @Test
    void unknownImageIs404() {
        assertThat(client().get("/api/images/00000000-0000-0000-0000-000000000000.jpg"))
                .hasStatus(HttpStatus.NOT_FOUND);
        // Encoded path traversal never reaches the controller: Spring's firewall rejects it (400).
        assertThat(client().get("/api/images/..%2F..%2Fetc%2Fpasswd.jpg")
                        .getResponse()
                        .getStatus())
                .isBetween(400, 404);
    }

    @Test
    void abandonedPreviewPhotosAreCleanedUp() throws IOException {
        TestClient owner = verifiedOwner();
        String orphan =
                JsonPath.read(body(owner.upload("/api/me/images", "file", "p.png", "image/png", png(50, 50))), "$.id");
        String used =
                JsonPath.read(body(owner.upload("/api/me/images", "file", "q.png", "image/png", png(50, 50))), "$.id");
        owner.post("/api/me/items", """
                {"name":"Używa zdjęcia","priority":"MUST_HAVE","imageId":"%s"}""".formatted(used));
        jdbc.update(
                "update item_images set created_at = now() - interval '2 days' where id in (?::uuid, ?::uuid)",
                orphan,
                used);

        imageService.deleteOrphans();

        assertThat(Files.exists(Path.of(app.imageStoragePath()).resolve(orphan + ".jpg")))
                .isFalse();
        assertThat(Files.exists(Path.of(app.imageStoragePath()).resolve(used + ".jpg")))
                .isTrue();
    }

    // --- spoiler protection baseline (golden rule 1) ----------------------------------------------------------------

    /**
     * Every owner-facing item endpoint is checked for anything reservation-like. Trivially true in Phase 2; it is the
     * guard that must keep passing once reservations exist (Phase 6).
     */
    @Test
    void ownerItemResponsesContainNoReservationData() {
        TestClient owner = verifiedOwner();
        long id = idOf(owner.post("/api/me/items", "{\"name\":\"Prezent\",\"priority\":\"MUST_HAVE\"}"));

        List<MvcTestResult> responses = List.of(
                owner.get("/api/me/items"),
                owner.get("/api/me/items?view=ARCHIVE"),
                owner.get("/api/me/items/" + id),
                owner.put("/api/me/items/" + id, "{\"name\":\"Prezent 2\",\"priority\":\"MUST_HAVE\"}"),
                owner.patch("/api/me/items/" + id + "/status", "{\"status\":\"ACTIVE\"}"));
        for (MvcTestResult response : responses) {
            assertThat(response).hasStatus(HttpStatus.OK);
            assertThat(body(response).toLowerCase())
                    .doesNotContain("reserv")
                    .doesNotContain("rezerw")
                    .doesNotContain("giver")
                    .doesNotContain("taken");
        }
        Map<String, Object> item = JsonPath.read(body(owner.get("/api/me/items/" + id)), "$");
        assertThat(item.keySet())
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
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private TestClient verifiedOwner() {
        String email = uniqueEmail();
        TestClient owner = client().registered(email, PASSWORD);
        verifyEmail(email);
        return owner;
    }

    static long idOf(MvcTestResult result) {
        Number id = JsonPath.read(body(result), "$.id");
        return id.longValue();
    }

    static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] png(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(Color.CYAN);
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
