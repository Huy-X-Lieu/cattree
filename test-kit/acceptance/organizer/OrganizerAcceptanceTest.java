package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** An organizer's venues, drafts, edits, posters, publish and cancel, and nobody else's hands on them. */
@Tag("acceptance")
@Tag("organizer")
class OrganizerAcceptanceTest extends ApiTest {

    private String email;
    private ApiClient host;
    private long venueId;

    @BeforeEach
    void logInAsOrganizer() {
        email = data.user("host");
        host = loggedIn(email);
        venueId = data.venue(data.userId(email), "Tucson", 200);
    }

    private static final String VENUE = """
            {"name":"Canyon Hall","kind":"HALL","capacity":300,"addressLine1":"200 Example Avenue","addressLine2":null,"city":"Tucson","region":"AZ",
             "postalCode":"85701","country":"US","timeZone":"America/Phoenix"}""";

    private String event(String title, String... changes) {
        String body = """
                {"title":"%s","summary":"A quartet plays standards.","description":"Two sets with a short break.",
                 "category":"MUSIC","format":"IN_PERSON","venueId":%d,"organizerName":"CatTree","doorsOpenAt":"2031-02-06T01:30:00Z",
                 "startsAt":"2031-02-06T02:00:00Z","endsAt":"2031-02-06T04:00:00Z","salesStartAt":"2026-01-05T00:00:00Z",
                 "salesEndAt":"2031-02-06T02:00:00Z","minAge":null,"maxPerOrder":4,"price":25.00,"capacity":120}""".formatted(title, venueId);
        for (int i = 0; i < changes.length; i += 2) {
            assertThat(body).contains(changes[i]);
            body = body.replace(changes[i], changes[i + 1]);
        }
        return body;
    }

    /** Saves the edit form the way the page does: with the version it loaded. Phase A has no versions yet and ignores the field. */
    private ApiClient.Response save(long id, String body) {
        String path = "/api/organizer/events/" + id;
        Map<String, Object> loaded = host.get(path).json("$");
        return host.put(path, body.replaceFirst("\\{", "{\"version\":" + loaded.getOrDefault("version", 0) + ","));
    }

    private long draft(String title) {
        ApiClient.Response created = host.post("/api/organizer/events", event(title));
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        return created.<Integer>json("$.eventId");
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void everyOrganizerRouteNeedsALogin() {
        long id = data.event().save();
        for (String path : List.of("/api/organizer/events", "/api/organizer/venues")) {
            assertError(visitor().get(path), 401, "NOT_LOGGED_IN");
        }
        for (String path : List.of("/api/organizer/events", "/api/organizer/venues", "/api/organizer/events/" + id + "/publish", "/api/organizer/events/" + id + "/cancel")) {
            assertError(visitor().post(path, "{}"), 401, "NOT_LOGGED_IN");
        }
    }

    @Test
    void anotherOrganizersEventDoesNotExistForYou() throws IOException {
        long id = data.event().save();
        String path = "/api/organizer/events/" + id;
        String title = jdbc.queryForObject("SELECT title FROM events WHERE id = ?", String.class, id);

        assertError(host.get(path), 404, "EVENT_NOT_FOUND");
        assertError(host.put(path, event("Hijacked", "\"title\"", "\"version\":0,\"title\"")), 404, "EVENT_NOT_FOUND");
        assertError(host.upload(path + "/poster", "p.png", "image/png", png(4, 4)), 404, "EVENT_NOT_FOUND");
        assertError(host.post(path + "/publish", "{}"), 404, "EVENT_NOT_FOUND");
        assertError(host.post(path + "/cancel", "{\"reason\":\"not mine\"}"), 404, "EVENT_NOT_FOUND");
        assertThat(host.get("/api/organizer/events").<Integer>json("$.totalItems")).as("the list shows only what you own").isZero();
        assertThat(jdbc.queryForMap("SELECT title, status FROM events WHERE id = ?", id)).containsEntry("title", title).containsEntry("status", "PUBLISHED");
        assertThat(loggedIn(data.admin("boss")).get(path).status()).as("an admin may manage any event").isEqualTo(200);
    }

    @Test
    void anotherOrganizersVenueCantBeUsedOrChanged() {
        long stranger = data.userId(data.user("stranger"));
        long theirs = data.venue(stranger, "Tucson", 200);

        assertError(host.post("/api/organizer/events", event("x", "\"venueId\":" + venueId, "\"venueId\":" + theirs)), 400, "VALIDATION");
        assertThat(host.put("/api/organizer/venues/" + theirs, VENUE).status()).isEqualTo(404);
        assertThat(host.get("/api/organizer/venues").<List<Integer>>json("$[*].id")).containsExactly((int) venueId);
    }

    @Test
    void anEventFitsItsVenue() {
        ApiClient.Response tooBig = host.post("/api/organizer/events", event("x", "\"capacity\":120", "\"capacity\":201"));

        assertError(tooBig, 400, "VALIDATION");
        assertThat(tooBig.<List<String>>json("$.errors[*].field")).containsExactly("capacity");
        assertThat(host.post("/api/organizer/events", event("x", "\"capacity\":120", "\"capacity\":200")).status()).isEqualTo(201);
    }

    @Test
    void anOnlineEventHasASecretLinkAndNoVenue() throws IOException {
        String online = event("Zoom Night " + TestData.unique("x"), "\"format\":\"IN_PERSON\",\"venueId\":" + venueId, "\"format\":\"ONLINE\",\"timeZone\":\"America/Phoenix\"");
        String link = "https://us02web.zoom.us/j/123456789?pwd=secret";

        assertError(host.post("/api/organizer/events", online.replace("\"timeZone\":\"America/Phoenix\",", "")), 400, "VALIDATION");
        for (String bad : List.of("http://zoom.us/j/1", "https://zoom.us.evil.example/j/1", "https://zoom.us@evil.example/j/1", "https://evilzoom.us/j/1", "javascript:alert(1)")) {
            assertError(host.post("/api/organizer/events", online.replace("\"timeZone\"", "\"joinUrl\":\"" + bad + "\",\"timeZone\"")), 400, "VALIDATION");
        }
        ApiClient.Response created = host.post("/api/organizer/events", online);
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        String path = "/api/organizer/events/" + created.<Integer>json("$.eventId");
        host.upload(path + "/poster", "p.png", "image/png", png(4, 4));
        assertError(host.post(path + "/publish", "{}"), 409, "NOT_READY");
        assertThat(save(created.<Integer>json("$.eventId"), online.replace("\"timeZone\"", "\"joinUrl\":\"" + link + "\",\"timeZone\"")).status()).isEqualTo(200);
        assertThat(host.post(path + "/publish", "{}").status()).isEqualTo(200);

        ApiClient.Response open = visitor().get("/api/events/" + created.<Integer>json("$.eventId"));
        assertThat(open.<String>json("$.format")).isEqualTo("ONLINE");
        assertThat(open.<Object>json("$.venue")).isNull();
        assertThat(open.body()).as("the public never sees the link").doesNotContain("secret").doesNotContain("joinUrl");
        assertThat(host.get(path).<String>json("$.joinUrl")).isEqualTo(link);
    }

    @Test
    void anOrganizerCreatesADraft() {
        String title = "Winter Jazz Night " + TestData.unique("x");

        ApiClient.Response created = host.post("/api/organizer/events", event(title));
        ApiClient.Response again = host.post("/api/organizer/events", event(title));

        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        String slug = created.json("$.slug");
        assertThat(slug).startsWith("winter-jazz-night-");
        assertThat(again.<String>json("$.slug")).isEqualTo(slug + "-2");
        Map<String, Object> row = jdbc.queryForMap("SELECT status, seats_left, capacity, price_cents, currency FROM events WHERE slug = ?", slug);
        assertThat(row).containsEntry("status", "DRAFT").containsEntry("seats_left", 120).containsEntry("capacity", 120)
                .containsEntry("price_cents", 2500).containsEntry("currency", "USD");
        assertError(visitor().get("/api/events/" + created.<Integer>json("$.eventId")), 404, "EVENT_NOT_FOUND");
        assertThat(host.get("/api/organizer/events?status=DRAFT").<List<String>>json("$.items[*].slug")).containsExactlyInAnyOrder(slug, slug + "-2");
    }

    @Test
    void badEventsAreRefused() {
        List<String> bad = List.of(
                event(""),
                event("x", "2031-02-06T04:00:00Z", "2031-02-06T01:00:00Z"),
                event("x", "\"salesEndAt\":\"2031-02-06T02:00:00Z\"", "\"salesEndAt\":\"2031-02-06T03:00:00Z\""),
                event("x", "\"doorsOpenAt\":\"2031-02-06T01:30:00Z\"", "\"doorsOpenAt\":\"2031-02-06T02:30:00Z\""),
                event("x", "\"capacity\":120", "\"capacity\":0"),
                event("x", "\"capacity\":120", "\"capacity\":50001"),
                event("x", "\"price\":25.00", "\"price\":-1"),
                event("x", "\"price\":25.00", "\"price\":25.001"),
                event("x", "\"price\":25.00", "\"price\":1000000.00"),
                event("x", "\"venueId\":" + venueId, "\"venueId\":999999999"));
        for (String body : bad) {
            assertError(host.post("/api/organizer/events", body), 400, "VALIDATION");
        }
    }

    @Test
    void anEditKeepsTheSeatsAndTheSlug() {
        long id = draft("Before " + TestData.unique("x"));
        String slug = jdbc.queryForObject("SELECT slug FROM events WHERE id = ?", String.class, id);
        jdbc.update("UPDATE events SET seats_left = 100 WHERE id = ?", id);

        ApiClient.Response saved = save(id, event("After"));

        assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
        assertThat(jdbc.queryForMap("SELECT title, slug, seats_left, capacity FROM events WHERE id = ?", id))
                .containsEntry("title", "After").containsEntry("slug", slug).containsEntry("seats_left", 100).containsEntry("capacity", 120);
        assertThat(save(id, event("After")).status())
                .as("saving an unchanged form").isEqualTo(200);
        assertError(host.put("/api/organizer/events/999999999", event("After", "\"title\"", "\"version\":0,\"title\"")), 404, "EVENT_NOT_FOUND");
        jdbc.update("UPDATE events SET seats_left = capacity WHERE id = ?", id);   // no sale took those seats, so put them back
    }

    @Test
    void venuesNeedARealTimeZone() {
        String venue = VENUE;

        ApiClient.Response created = host.post("/api/organizer/venues", venue);
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        int id = created.json("$.venueId");
        assertThat(host.put("/api/organizer/venues/" + id, venue.replace("Canyon", "River")).status()).isEqualTo(200);
        assertThat(host.get("/api/organizer/venues").<List<String>>json("$[?(@.id == " + id + ")].name")).containsExactly("River Hall");

        ApiClient.Response badZone = host.post("/api/organizer/venues", venue.replace("America/Phoenix", "Arizona/Tucson"));
        assertError(badZone, 400, "VALIDATION");
        assertThat(badZone.<List<String>>json("$.errors[*].field")).containsExactly("timeZone");
        assertError(host.post("/api/organizer/venues", venue.replace("\"Tucson\"", "\"\"")), 400, "VALIDATION");
        assertError(host.post("/api/organizer/venues", venue.replace("300", "0")), 400, "VALIDATION");
        assertError(host.post("/api/organizer/venues", venue.replace("300", "50001")), 400, "VALIDATION");
        assertThat(host.put("/api/organizer/venues/999999999", venue).status()).isEqualTo(404);
    }

    @Test
    void aPosterIsJudgedByItsBytes() throws IOException {
        long id = draft("Poster " + TestData.unique("x"));
        String path = "/api/organizer/events/" + id + "/poster";

        assertError(host.upload(path, "poster.png", "image/png", "just some notes".getBytes(StandardCharsets.UTF_8)), 400, "NOT_AN_IMAGE");
        ApiClient.Response stored = host.upload(path, "../../application.properties", "text/plain", png(40, 30));

        assertThat(stored.status()).as(stored.toString()).isEqualTo(200);
        String url = stored.json("$.posterUrl");
        assertThat(url).matches("/api/posters/[0-9a-f-]{36}\\.png");
        ApiClient.Response image = visitor().get(url);
        assertThat(image.status()).isEqualTo(200);
        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.header("Cache-Control")).contains("max-age=31536000").contains("public").contains("immutable");
        assertThat(visitor().get("/api/posters/nope.png").status()).isEqualTo(404);
        assertError(host.upload("/api/organizer/events/999999999/poster", "p.png", "image/png", png(4, 4)), 404, "EVENT_NOT_FOUND");
    }

    @Test
    void aSmallFileWithAHugePictureIsRefusedBeforeItIsDecoded() throws IOException {
        long id = draft("Bomb " + TestData.unique("x"));
        byte[] bomb = png(4, 4);
        java.nio.ByteBuffer.wrap(bomb).putInt(16, 30_000).putInt(20, 30_000);     // the width and the height in the PNG header
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(bomb, 12, 17);
        java.nio.ByteBuffer.wrap(bomb).putInt(29, (int) crc.getValue());

        assertError(host.upload("/api/organizer/events/" + id + "/poster", "tiny.png", "image/png", bomb), 400, "IMAGE_TOO_LARGE");
    }

    @Test
    void aPosterOverFiveMegabytesIsRefused() {
        long id = draft("Big " + TestData.unique("x"));

        assertError(host.upload("/api/organizer/events/" + id + "/poster", "big.png", "image/png", new byte[6 * 1024 * 1024]), 413, "FILE_TOO_LARGE");
    }

    @Test
    void publishNeedsAPosterAndIsSafeToRepeat() throws IOException {
        long id = draft("Publish " + TestData.unique("x"));
        String publish = "/api/organizer/events/" + id + "/publish";

        assertError(host.post(publish, "{}"), 409, "NOT_READY");
        host.upload("/api/organizer/events/" + id + "/poster", "p.png", "image/png", png(10, 10));
        assertThat(host.post(publish, "{}").status()).isEqualTo(200);
        assertThat(host.post(publish, "{}").status()).as("a second click").isEqualTo(200);
        assertThat(visitor().get("/api/events/" + id).status()).isEqualTo(200);
        assertError(host.post("/api/organizer/events/999999999/publish", "{}"), 404, "EVENT_NOT_FOUND");
    }

    @Test
    void cancelHidesTheEventAndIsSafeToRepeat() {
        long id = data.event().owner(email).save();
        String cancel = "/api/organizer/events/" + id + "/cancel";

        assertError(host.post(cancel, "{\"reason\":\"\"}"), 400, "VALIDATION");
        assertThat(host.post(cancel, "{\"reason\":\"The band is ill.\"}").status()).isEqualTo(200);
        assertThat(host.post(cancel, "{\"reason\":\"The band is ill.\"}").status()).as("a second click").isEqualTo(200);
        assertError(visitor().get("/api/events/" + id), 404, "EVENT_NOT_FOUND");
        assertError(host.post("/api/organizer/events/" + id + "/publish", "{}"), 409, "NOT_READY");
        assertError(host.post("/api/organizer/events/999999999/cancel", "{\"reason\":\"x\"}"), 404, "EVENT_NOT_FOUND");
    }
}
