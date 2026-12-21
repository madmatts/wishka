package pl.wishka.sharing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.TestClient;

/** People, lists, circles and shares for the sharing tests. */
abstract class SharingFixture extends AbstractIntegrationTest {

    static final String PASSWORD = "kot-w-butach-27";

    record Person(String email, TestClient client) {}

    Person person(String name) {
        Person person = unverified(name);
        verifyEmail(person.email);
        return person;
    }

    Person unverified(String name) {
        String email = uniqueEmail();
        TestClient client = client();
        assertThat(client.register(email, PASSWORD, name)).hasStatus(HttpStatus.CREATED);
        return new Person(email, client);
    }

    static long list(Person owner, String name) {
        return created(owner.client.post("/api/me/wishlists", "{\"name\":\"%s\"}".formatted(name)));
    }

    static long item(Person owner, String name) {
        return created(owner.client.post("/api/me/items", """
                {"name":"%s","priority":"MUST_HAVE","description":"Opis dla bliskich","note":"PRYWATNA-NOTATKA",
                 "price":39.99,"currency":"PLN","url":"https://sklep.example/p/1"}""".formatted(name)));
    }

    static long itemOn(Person owner, long list, String name) {
        long item = item(owner, name);
        assertThat(owner.client.post("/api/me/wishlists/" + list + "/items/" + item))
                .hasStatus(HttpStatus.OK);
        return item;
    }

    static long circle(Person owner, String name) {
        return created(owner.client.post("/api/me/circles", "{\"name\":\"%s\"}".formatted(name)));
    }

    /** Membership without the invitation emails (that flow is covered by CircleIT). */
    void join(long circle, Person member) {
        jdbc.update("insert into circle_members (circle_id, user_id) values (?, ?)", circle, userId(member));
    }

    static MvcTestResult share(Person owner, long list, Long... circles) {
        return owner.client.put(
                "/api/me/wishlists/" + list + "/shares",
                "{\"circleIds\":[%s]}"
                        .formatted(Arrays.stream(circles).map(String::valueOf).collect(Collectors.joining(","))));
    }

    static String shareToken(Person owner, long list) {
        return JsonPath.read(body(owner.client.post("/api/me/wishlists/" + list + "/share-link")), "$.shareLink.token");
    }

    long userId(Person person) {
        Long id = jdbc.queryForObject("select id from users where email = ?", Long.class, person.email);
        assertThat(id).isNotNull();
        return id;
    }

    static long created(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.CREATED);
        Number id = JsonPath.read(body(result), "$.id");
        return id.longValue();
    }

    static String body(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
