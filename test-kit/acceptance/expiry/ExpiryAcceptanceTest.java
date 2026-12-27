package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The sweeper, the order pages and the rules that must hold after everything above. */
@Tag("acceptance")
@Tag("expiry")
class ExpiryAcceptanceTest extends ApiTest {

    private long held(ApiClient client, long eventId, int quantity) {
        ApiClient.Response response = client.post("/api/events/" + eventId + "/hold", "{\"quantity\":" + quantity + "}");
        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        return response.<Integer>json("$.saleId");
    }

    private void expireAt(long sale, Instant when) {
        jdbc.update("UPDATE sales SET expires_at = ? WHERE id = ?", LocalDateTime.ofInstant(when, ZoneOffset.UTC), sale);
    }

    private void waitForStatus(long sale, String status) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (!data.saleStatus(sale).equals(status) && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
        }
        assertThat(data.saleStatus(sale)).isEqualTo(status);
    }

    @Test
    void theSweeperGivesTheSeatsBackOnce() throws Exception {
        long event = data.event().save();
        long due = held(loggedIn(data.user("late")), event, 2);
        long fresh = held(loggedIn(data.user("fresh")), event, 3);
        expireAt(due, Instant.now().minusSeconds(1));

        waitForStatus(due, "EXPIRED");
        Thread.sleep(500);

        assertThat(data.saleStatus(fresh)).isEqualTo("HELD");
        assertThat(data.seatsLeft(event)).isEqualTo(47);
    }

    @Test
    void payingAtTheMomentOfExpiryLeavesOneStory() throws Exception {
        for (int round = 0; round < 6; round++) {
            String email = data.user("edge");
            ApiClient client = loggedIn(email);
            long event = data.event().save();
            long sale = held(client, event, 1);
            expireAt(sale, Instant.now().plusMillis(150));
            Thread.sleep(120 + round * 10L);

            client.post("/api/sales/" + sale + "/confirm", "{\"paymentToken\":\"tok_ok\"}");
            Thread.sleep(500);

            boolean paid = data.saleStatus(sale).equals("CONFIRMED");
            assertThat(data.saleStatus(sale)).isIn("CONFIRMED", "EXPIRED");
            assertThat(data.seatsLeft(event)).isEqualTo(paid ? 49 : 50);
            assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE sale_id = ?", sale)).isEqualTo(paid ? 1 : 0);
        }
    }

    @Test
    void aSaleTellsTheBrowserHowLongIsLeft() {
        ApiClient client = loggedIn(data.user("timer"));
        long sale = held(client, data.event().save(), 1);

        ApiClient.Response view = client.get("/api/sales/" + sale);

        assertThat(view.status()).as(view.toString()).isEqualTo(200);
        assertThat(view.<String>json("$.status")).isEqualTo("HELD");
        assertThat(view.<Integer>json("$.secondsLeft")).isBetween(280, 300);
    }

    @Test
    void myOrdersComeNewestFirstAndOnlyMine() {
        ApiClient client = loggedIn(data.user("orders"));
        long first = held(client, data.event().save(), 1);
        long second = held(client, data.event().save(), 1);
        held(loggedIn(data.user("other")), data.event().save(), 1);

        List<Integer> ids = client.get("/api/me/sales").json("$.items[*].id");

        assertThat(ids).containsExactly((int) second, (int) first);
    }

    @Test
    void theRulesHoldForEveryEventInTheDatabase() {
        assertThat(jdbc.queryForList("""
                SELECT e.id FROM events e
                WHERE e.capacity <> e.seats_left + (SELECT COALESCE(SUM(s.quantity), 0) FROM sales s
                                                    WHERE s.event_id = e.id AND s.status IN ('HELD', 'CONFIRMED'))""", Long.class))
                .as("seats left + held + sold = capacity").isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT s.id FROM sales s
                WHERE s.status = 'CONFIRMED'
                  AND s.quantity <> (SELECT COUNT(*) FROM tickets t WHERE t.sale_id = s.id)""", Long.class))
                .as("a confirmed sale has one ticket per seat").isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT s.id FROM sales s
                WHERE (SELECT COUNT(*) FROM payments p WHERE p.sale_id = s.id AND p.status = 'SUCCEEDED')
                      <> IF(s.status = 'CONFIRMED' AND s.total_cents > 0, 1, 0)""", Long.class))
                .as("a paid sale has one successful payment").isEmpty();
    }
}
