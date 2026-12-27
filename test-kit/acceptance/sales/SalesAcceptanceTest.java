package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Hold, confirm, release, tickets, the QR code and check-in, with the races that matter. */
@Tag("acceptance")
@Tag("sales")
class SalesAcceptanceTest extends ApiTest {

    private String email;
    private ApiClient user;

    @BeforeEach
    void logIn() {
        email = data.user("buyer");
        user = loggedIn(email);
    }

    private static ApiClient.Response hold(ApiClient client, long eventId, int quantity) {
        return client.post("/api/events/" + eventId + "/hold", "{\"quantity\":" + quantity + "}");
    }

    private long held(ApiClient client, long eventId, int quantity) {
        ApiClient.Response response = hold(client, eventId, quantity);
        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        return response.<Integer>json("$.saleId");
    }

    private static ApiClient.Response pay(ApiClient client, long saleId, String token) {
        return client.post("/api/sales/" + saleId + "/confirm", "{\"paymentToken\":\"" + token + "\"}");
    }

    @Test
    void aHoldTakesTheSeatsAndStoresThePrice() {
        long event = data.event().set("price_cents", 2500).seats(10).save();

        ApiClient.Response response = hold(user, event, 2);

        assertThat(response.status()).as(response.toString()).isEqualTo(201);
        assertThat(response.<String>json("$.orderNumber")).matches("CT-[A-HJ-NP-Z2-9]{8}");
        ApiClient.Response sale = user.get("/api/sales/" + response.<Integer>json("$.saleId"));
        assertThat(sale.<String>json("$.status")).isEqualTo("HELD");
        assertThat(sale.<Integer>json("$.unitPriceCents")).isEqualTo(2500);
        assertThat(sale.<Integer>json("$.feeCents")).isEqualTo(500);
        assertThat(sale.<Integer>json("$.totalCents")).isEqualTo(5500);
        assertThat(sale.<Integer>json("$.secondsLeft")).isBetween(280, 300);
        assertThat(data.seatsLeft(event)).isEqualTo(8);
    }

    @Test
    void aRefusedHoldChangesNothing() {
        Instant now = Instant.now();
        long open = data.event().seats(3).save();
        long soldOut = data.event().seats(1).save();
        held(loggedIn(data.user("faster")), soldOut, 1);
        long notYet = data.event().set("sales_start_at", now.plusSeconds(3600)).save();
        long closed = data.event().set("sales_end_at", now.minusSeconds(60)).save();
        long draft = data.event().set("status", "DRAFT").save();

        assertError(hold(user, open, 0), 400, "VALIDATION");
        assertError(hold(user, open, 5), 400, "VALIDATION");
        assertError(hold(user, open, 4), 409, "NOT_ENOUGH_SEATS");
        assertError(hold(user, soldOut, 1), 409, "SOLD_OUT");
        assertError(hold(user, notYet, 1), 409, "SALES_CLOSED");
        assertError(hold(user, closed, 1), 409, "SALES_CLOSED");
        assertError(hold(user, draft, 1), 404, "EVENT_NOT_FOUND");
        assertError(hold(visitor(), open, 1), 401, "NOT_LOGGED_IN");
        assertThat(data.seatsLeft(open)).isEqualTo(3);
        assertThat(data.count("SELECT COUNT(*) FROM sales WHERE event_id = ?", open)).isZero();
    }

    @Test
    void aSecondHoldPointsAtTheFirst() {
        long event = data.event().save();
        long sale = held(user, event, 2);

        ApiClient.Response again = hold(user, event, 1);

        assertError(again, 409, "ALREADY_HOLDING");
        assertThat(again.<Integer>json("$.saleId").longValue()).isEqualTo(sale);
        assertThat(data.seatsLeft(event)).isEqualTo(48);
    }

    @Test
    void twentyPeopleRaceForTheLastSeat() throws Exception {
        long event = data.event().seats(1).save();
        List<ApiClient> people = IntStream.range(0, 20).mapToObj(i -> loggedIn(data.user("racer"))).toList();

        List<ApiClient.Response> answers = allAtOnce(20, i -> () -> hold(people.get(i), event, 1));

        assertThat(answers).filteredOn(a -> a.status() == 201).hasSize(1);
        assertThat(answers).filteredOn(a -> a.status() == 409).hasSize(19);
        assertThat(data.seatsLeft(event)).isZero();
    }

    @Test
    void twentyPeopleAskForTwoOfTheLastThreeSeats() throws Exception {
        long event = data.event().seats(3).save();
        List<ApiClient> people = IntStream.range(0, 20).mapToObj(i -> loggedIn(data.user("racer"))).toList();

        List<ApiClient.Response> answers = allAtOnce(20, i -> () -> hold(people.get(i), event, 2));

        assertThat(answers).filteredOn(a -> a.status() == 201).hasSize(1);
        assertThat(answers).filteredOn(a -> a.status() == 409).hasSize(19);
        assertThat(data.seatsLeft(event)).isEqualTo(1);
    }

    @Test
    void aFreeOrderNeedsNoPayment() {
        long event = data.event().set("price_cents", 0).save();
        long sale = held(user, event, 2);

        assertThat(pay(user, sale, "tok_ok").status()).isEqualTo(200);
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ?", sale)).isZero();
        assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE sale_id = ?", sale)).isEqualTo(2);
    }

    @Test
    void payingCreatesOneTicketPerSeat() {
        long event = data.event().save();
        long sale = held(user, event, 2);

        ApiClient.Response paid = pay(user, sale, "tok_ok");

        assertThat(paid.status()).as(paid.toString()).isEqualTo(200);
        assertThat(paid.<List<String>>json("$.ticketCodes")).hasSize(2).doesNotHaveDuplicates().allMatch(code -> code.matches("[A-HJ-NP-Z2-9]{16}"));
        assertThat(user.get("/api/me/tickets").<List<String>>json("$[*].code")).containsExactlyInAnyOrderElementsOf(paid.json("$.ticketCodes"));
        assertThat(data.saleStatus(sale)).isEqualTo("CONFIRMED");
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ? AND status = 'SUCCEEDED'", sale)).isEqualTo(1);
        assertError(pay(user, sale, "tok_ok"), 409, "ALREADY_CONFIRMED");
    }

    @Test
    void aDeclinedCardKeepsTheHoldAndIsRecorded() {
        long event = data.event().save();
        long sale = held(user, event, 1);

        assertError(pay(user, sale, "tok_declined"), 402, "PAYMENT_DECLINED");

        assertThat(data.saleStatus(sale)).isEqualTo("HELD");
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ? AND status = 'DECLINED'", sale)).isEqualTo(1);
        assertThat(pay(user, sale, "tok_ok").status()).as("the second card works").isEqualTo(200);
    }

    @Test
    void tenConfirmsAtOnceChargeOnce() throws Exception {
        long event = data.event().save();
        long sale = held(user, event, 2);
        List<ApiClient> tabs = IntStream.range(0, 10).mapToObj(i -> loggedIn(email)).toList();

        List<ApiClient.Response> answers = allAtOnce(10, i -> () -> pay(tabs.get(i), sale, "tok_ok"));

        assertThat(answers).filteredOn(a -> a.status() == 200).hasSize(1);
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ? AND status = 'SUCCEEDED'", sale)).isEqualTo(1);
        assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE sale_id = ?", sale)).isEqualTo(2);
    }

    @Test
    void anExpiredHoldCantBePaid() {
        long event = data.event().save();
        long sale = held(user, event, 1);
        jdbc.update("UPDATE sales SET expires_at = ? WHERE id = ?", java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).minusSeconds(1), sale);

        assertError(pay(user, sale, "tok_ok"), 410, "HOLD_EXPIRED");
        assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ?", sale)).isZero();
    }

    @Test
    void releasingGivesTheSeatsBackOnce() {
        long event = data.event().save();
        long sale = held(user, event, 3);

        for (int i = 0; i < 2; i++) {
            assertThat(user.post("/api/sales/" + sale + "/release", "{}").status()).as("a repeated release is not an error").isEqualTo(200);
        }

        assertThat(data.seatsLeft(event)).isEqualTo(50);
        assertThat(data.saleStatus(sale)).isEqualTo("RELEASED");
        assertThat(hold(user, event, 1).status()).as("a new hold is allowed").isEqualTo(201);
    }

    @Test
    void aPaidOrderCantBeReleased() {
        long sale = held(user, data.event().save(), 1);
        pay(user, sale, "tok_ok");

        assertError(user.post("/api/sales/" + sale + "/release", "{}"), 409, "NOT_HELD");
    }

    @Test
    void payingAndReleasingAtOnceLeavesOneStory() throws Exception {
        for (int round = 0; round < 10; round++) {
            long event = data.event().save();
            long sale = held(user, event, 2);
            List<ApiClient> tabs = List.of(loggedIn(email), loggedIn(email));

            allAtOnce(2, i -> () -> i == 0 ? pay(tabs.get(0), sale, "tok_ok") : tabs.get(1).post("/api/sales/" + sale + "/release", "{}"));

            boolean paid = data.saleStatus(sale).equals("CONFIRMED");
            assertThat(data.saleStatus(sale)).isIn("CONFIRMED", "RELEASED");
            assertThat(data.seatsLeft(event)).isEqualTo(paid ? 48 : 50);
            assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE sale_id = ?", sale)).isEqualTo(paid ? 2 : 0);
            assertThat(data.count("SELECT COUNT(*) FROM payments WHERE sale_id = ? AND status = 'SUCCEEDED'", sale)).isEqualTo(paid ? 1 : 0);
        }
    }

    @Test
    void anotherPersonsOrderDoesNotExist() {
        long sale = held(user, data.event().save(), 1);
        ApiClient stranger = loggedIn(data.user("stranger"));

        assertError(stranger.get("/api/sales/" + sale), 404, "SALE_NOT_FOUND");
        assertError(pay(stranger, sale, "tok_ok"), 404, "SALE_NOT_FOUND");
        assertError(stranger.post("/api/sales/" + sale + "/release", "{}"), 404, "SALE_NOT_FOUND");
        assertThat(data.saleStatus(sale)).isEqualTo("HELD");
    }

    @Test
    void theQrCodeBelongsToItsOwner() {
        long sale = held(user, data.event().save(), 1);
        String code = pay(user, sale, "tok_ok").<List<String>>json("$.ticketCodes").getFirst();

        ApiClient.Response qr = user.get("/api/tickets/" + code + "/qr.png");

        assertThat(qr.status()).isEqualTo(200);
        assertThat(qr.contentType()).isEqualTo("image/png");
        assertThat(qr.bytes()).startsWith(0x89, 'P', 'N', 'G');
        assertThat(loggedIn(data.user("stranger")).get("/api/tickets/" + code + "/qr.png").status()).isEqualTo(404);
        assertThat(loggedIn(data.admin("door")).get("/api/tickets/" + code + "/qr.png").status()).isEqualTo(200);
    }

    @Test
    void aTicketChecksInOnce() throws Exception {
        String door = data.user("door");
        long sale = held(user, data.event().owner(door).save(), 1);
        String code = pay(user, sale, "tok_ok").<List<String>>json("$.ticketCodes").getFirst();
        List<ApiClient> scanners = IntStream.range(0, 6).mapToObj(i -> loggedIn(door)).toList();
        String path = "/api/organizer/tickets/" + code + "/check-in";

        assertError(user.post(path, "{}"), 404, "TICKET_NOT_FOUND");
        List<ApiClient.Response> scans = allAtOnce(6, i -> () -> scanners.get(i).post(path, "{}"));

        assertThat(scans).filteredOn(a -> a.status() == 200).hasSize(1);
        assertThat(scans).filteredOn(a -> a.status() == 409).hasSize(5).allMatch(a -> a.code().equals("ALREADY_USED"));
        assertThat(scanners.getFirst().post("/api/organizer/tickets/AAAAAAAAAAAAAAAA/check-in", "{}").status()).isEqualTo(404);
    }

    @Test
    void anOnlineTicketOpensTheMeetingShortlyBeforeTheStart() {
        String link = "https://us02web.zoom.us/j/123456789?pwd=secret";
        long event = data.event().online(link).save();
        long sale = held(user, event, 1);
        String path = "/api/tickets/" + pay(user, sale, "tok_ok").<List<String>>json("$.ticketCodes").getFirst() + "/join";

        ApiClient.Response early = user.post(path, "{}");
        assertError(early, 409, "TOO_EARLY");
        assertThat(early.body()).doesNotContain("secret");
        jdbc.update("UPDATE events SET starts_at = UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE, ends_at = UTC_TIMESTAMP(6) + INTERVAL 70 MINUTE WHERE id = ?", event);

        ApiClient.Response join = user.post(path, "{}");
        assertThat(join.status()).as(join.toString()).isEqualTo(200);
        assertThat(join.<String>json("$.joinUrl")).isEqualTo(link);
        assertThat(join.header("Cache-Control")).contains("no-store");
        assertThat(user.post(path, "{}").status()).as("a dropped connection may join again").isEqualTo(200);
        assertError(loggedIn(data.user("stranger")).post(path, "{}"), 404, "TICKET_NOT_FOUND");
        assertThat(data.count("SELECT COUNT(*) FROM tickets WHERE event_id = ? AND status = 'USED'", event)).isEqualTo(1);
        jdbc.update("UPDATE events SET starts_at = UTC_TIMESTAMP(6) - INTERVAL 70 MINUTE, ends_at = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?", event);
        assertError(user.post(path, "{}"), 410, "EVENT_ENDED");
    }
}
