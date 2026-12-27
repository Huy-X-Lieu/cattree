package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** A payment that is sent twice, and the key that keeps it from charging twice. */
@Tag("acceptance")
@Tag("retry")
class RetryAcceptanceTest extends ApiTest {

    private long held(ApiClient client, long event, int quantity) {
        ApiClient.Response response = client.post("/api/events/" + event + "/hold", "{\"quantity\":" + quantity + "}");
        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        return response.<Integer>json("$.saleId");
    }

    private static ApiClient.Response pay(ApiClient client, long sale, String token, String key) {
        return client.post("/api/sales/" + sale + "/confirm", "{\"paymentToken\":\"" + token + "\"}", key == null ? Map.of() : Map.of("Idempotency-Key", key));
    }

    @Test
    void aRetriedPaymentChargesOnce() throws Exception {
        String email = data.user("retry");
        long event = data.event().save();
        long sale = held(loggedIn(email), event, 2);
        List<ApiClient> tabs = IntStream.range(0, 8).mapToObj(i -> loggedIn(email)).toList();

        List<ApiClient.Response> answers = allAtOnce(8, i -> () -> pay(tabs.get(i), sale, "tok_ok", "key-12345"));

        assertThat(answers).allMatch(r -> r.status() == 200);
        assertThat(answers).extracting(r -> r.<List<String>>json("$.ticketCodes")).containsOnly(answers.getFirst().<List<String>>json("$.ticketCodes"));
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ?", sale)).isEqualTo(1);
        assertError(pay(tabs.getFirst(), sale, "tok_ok", "another-key"), 409, "ALREADY_CONFIRMED");
    }

    @Test
    void aNewCardIsANewAttemptWithANewKey() {
        ApiClient client = loggedIn(data.user("cards"));
        long sale = held(client, data.event().save(), 1);

        assertError(pay(client, sale, "tok_declined", "attempt-1"), 402, "PAYMENT_DECLINED");
        assertError(pay(client, sale, "tok_ok", "attempt-1"), 409, "KEY_REUSED");
        assertThat(pay(client, sale, "tok_ok", "attempt-2").status()).isEqualTo(200);
    }

    /** A rule on the Idempotency-Key header makes Spring report every validation error through another exception. */
    @Test
    void aBadConfirmNamesTheField() {
        ApiClient alice = loggedIn(data.user("alice"));
        ApiClient.Response noToken = alice.post("/api/sales/1/confirm", "{}");
        assertError(noToken, 400, "VALIDATION");
        assertThat((java.util.List<String>) noToken.json("$.errors[*].field")).contains("paymentToken");
        assertError(alice.post("/api/sales/1/confirm", "{\"paymentToken\":\"tok_ok\"}", Map.of("Idempotency-Key", "short")), 400, "VALIDATION");
    }
}
