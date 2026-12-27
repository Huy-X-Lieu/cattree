package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Two people edit one event, and a capacity that moves together with its seats. */
@Tag("acceptance")
@Tag("editing")
class EditingAcceptanceTest extends ApiTest {

    private static String edit(ApiClient host, long id, int version, int capacity, String title) {
        Map<String, Object> e = host.get("/api/organizer/events/" + id).json("$");
        return """
                {"title":"%s","summary":"One line","description":"Text","category":"MUSIC","format":"IN_PERSON","venueId":%s,"organizerName":"CatTree",
                 "doorsOpenAt":"%s","startsAt":"%s","endsAt":"%s","salesStartAt":"%s","salesEndAt":"%s","maxPerOrder":4,"price":15,"capacity":%d,"version":%d}"""
                .formatted(title, ((Map<?, ?>) e.get("venue")).get("id"), e.get("doorsOpenAt"), e.get("startsAt"), e.get("endsAt"), e.get("salesStartAt"), e.get("salesEndAt"), capacity, version);
    }

    private long held(ApiClient client, long event, int quantity) {
        ApiClient.Response response = client.post("/api/events/" + event + "/hold", "{\"quantity\":" + quantity + "}");
        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        return response.<Integer>json("$.saleId");
    }

    @Test
    void theSecondEditorIsToldInsteadOfOverwriting() throws Exception {
        String email = data.user("host");
        long event = data.event().owner(email).save();
        ApiClient a = loggedIn(email);
        ApiClient b = loggedIn(email);
        String formA = edit(a, event, 0, 50, "From A");
        String formB = edit(b, event, 0, 50, "From B");

        List<ApiClient.Response> answers = allAtOnce(2, i -> () -> i == 0 ? a.put("/api/organizer/events/" + event, formA) : b.put("/api/organizer/events/" + event, formB));

        assertThat(answers).filteredOn(r -> r.status() == 200).hasSize(1);
        assertThat(answers).filteredOn(r -> r.status() == 409).hasSize(1).allMatch(r -> r.code().equals("STALE_VERSION"));
        String winner = answers.get(0).status() == 200 ? "From A" : "From B";
        assertThat(jdbc.queryForMap("SELECT title, version FROM events WHERE id = ?", event)).containsEntry("title", winner).containsEntry("version", 1);
    }

    @Test
    void capacityMovesWithTheSeatsAndNeverBelowTheTakenOnes() {
        String email = data.user("host");
        long event = data.event().owner(email).seats(50).save();
        held(loggedIn(data.user("buyer")), event, 4);
        ApiClient host = loggedIn(email);
        String path = "/api/organizer/events/" + event;

        assertThat(host.put(path, edit(host, event, 0, 80, "Bigger")).status()).isEqualTo(200);
        assertThat(data.seatsLeft(event)).isEqualTo(76);
        ApiClient.Response tooLow = host.put(path, edit(host, event, 1, 3, "Too small"));
        assertError(tooLow, 409, "CAPACITY_TOO_LOW");
        assertThat(tooLow.<Integer>json("$.seatsTaken")).isEqualTo(4);
        assertThat(host.put(path, edit(host, event, 1, 4, "Exactly full")).status()).isEqualTo(200);
        assertThat(data.seatsLeft(event)).isZero();
    }
}
