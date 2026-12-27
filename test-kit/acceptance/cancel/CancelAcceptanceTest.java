package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** A cancelled event pays everybody back once, also while buyers are still paying. */
@Tag("acceptance")
@Tag("cancel")
class CancelAcceptanceTest extends ApiTest {

    private long held(ApiClient client, long event, int quantity) {
        ApiClient.Response response = client.post("/api/events/" + event + "/hold", "{\"quantity\":" + quantity + "}");
        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        return response.<Integer>json("$.saleId");
    }

    private static ApiClient.Response pay(ApiClient client, long sale, String token, String key) {
        return client.post("/api/sales/" + sale + "/confirm", "{\"paymentToken\":\"" + token + "\"}", key == null ? Map.of() : Map.of("Idempotency-Key", key));
    }

    @Test
    void cancellingPaysEveryoneBackOnce() {
        String email = data.user("host");
        long event = data.event().owner(email).seats(50).save();
        ApiClient payer = loggedIn(data.user("payer"));
        long paid = held(payer, event, 2);
        String code = pay(payer, paid, "tok_ok", null).<List<String>>json("$.ticketCodes").getFirst();
        long open = held(loggedIn(data.user("holder")), event, 3);
        ApiClient host = loggedIn(email);

        for (int i = 0; i < 2; i++) {
            assertThat(host.post("/api/organizer/events/" + event + "/cancel", "{\"reason\":\"The venue flooded.\"}").status()).isEqualTo(200);
        }

        assertThat(data.saleStatus(paid)).isEqualTo("REFUNDED");
        assertThat(data.saleStatus(open)).isEqualTo("RELEASED");
        assertThat(data.seatsLeft(event)).isEqualTo(50);
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ? AND status = 'REFUNDED'", paid)).isEqualTo(1);
        assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE sale_id = ? AND status = 'VOID'", paid)).isEqualTo(2);
        assertError(host.post("/api/organizer/tickets/" + code + "/check-in", "{}"), 409, "TICKET_VOID");
    }

    @Test
    void cancellingWhileBuyersPayAndLeaveBreaksNothing() throws Exception {
        for (int round = 0; round < 5; round++) {
            String email = data.user("host");
            ApiClient host = loggedIn(email);
            long event = data.event().owner(email).seats(100).save();
            List<ApiClient> buyers = IntStream.range(0, 16).mapToObj(i -> loggedIn(data.user("b"))).toList();
            List<Long> sales = new ArrayList<>();
            for (ApiClient buyer : buyers) sales.add(held(buyer, event, 1));

            List<ApiClient.Response> answers = allAtOnce(17, i -> () -> i == 16
                    ? host.post("/api/organizer/events/" + event + "/cancel", "{\"reason\":\"flood\"}")
                    : i % 2 == 0 ? pay(buyers.get(i), sales.get(i), "tok_ok", null) : buyers.get(i).post("/api/sales/" + sales.get(i) + "/release", "{}"));

            assertThat(answers).as("no request may die of a deadlock").noneMatch(r -> r.status() >= 500);
            assertThat(data.count("SELECT COUNT(*) FROM sales WHERE event_id = ? AND status IN ('HELD', 'CONFIRMED')", event)).isZero();
            assertThat(data.seatsLeft(event)).isEqualTo(100);
        }
    }
}
