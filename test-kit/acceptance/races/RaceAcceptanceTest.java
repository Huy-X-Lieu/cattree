package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Four races that the other tests don't show. Three of them usually fail on a first, careful version of the hold and the release.
 * Before you run one, write down what you expect and why.
 */
@Tag("acceptance")
@Tag("races")
class RaceAcceptanceTest extends ApiTest {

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

    @Test
    void oneUserWithEightTabsHoldsOnce() throws Exception {
        List<ApiClient> tabs = IntStream.range(0, 8).mapToObj(i -> loggedIn(email)).toList();
        for (int round = 0; round < 5; round++) {
            long event = data.event().save();

            List<ApiClient.Response> answers = allAtOnce(8, i -> () -> hold(tabs.get(i), event, 2));

            assertThat(answers).as(answers.toString()).filteredOn(a -> a.status() == 201).hasSize(1);
            assertThat(answers).filteredOn(a -> a.status() != 201).allMatch(a -> a.status() == 409 && a.code().equals("ALREADY_HOLDING"));
            assertThat(data.seatsLeft(event)).isEqualTo(48);
        }
    }

    @Test
    void everyLoserIsToldTheTruth() throws Exception {
        long event = data.event().seats(1).save();
        List<ApiClient> people = IntStream.range(0, 20).mapToObj(i -> loggedIn(data.user("racer"))).toList();

        List<ApiClient.Response> answers = allAtOnce(20, i -> () -> hold(people.get(i), event, 1));

        assertThat(answers).filteredOn(a -> a.status() == 409).extracting(ApiClient.Response::code)
                .as("the last seat is gone, so \"not enough seats\" is the wrong story").containsOnly("SOLD_OUT");
    }

    @Test
    void oneReleaseClickedEightTimesAnswers200EveryTime() throws Exception {
        long event = data.event().save();
        List<ApiClient> tabs = IntStream.range(0, 8).mapToObj(i -> loggedIn(email)).toList();

        for (int round = 0; round < 5; round++) {
            long sale = held(user, event, 3);
            List<ApiClient.Response> answers = allAtOnce(8, i -> () -> tabs.get(i).post("/api/sales/" + sale + "/release", "{}"));

            assertThat(answers).as("a repeated release is not an error").allMatch(a -> a.status() == 200);
            assertThat(data.seatsLeft(event)).isEqualTo(50);
            assertThat(data.saleStatus(sale)).isEqualTo("RELEASED");
        }
    }

    @Test
    void manyPeopleReleaseTheirSeatsForOneEventAtOnce() throws Exception {
        long event = data.event().save();
        List<ApiClient> people = IntStream.range(0, 12).mapToObj(i -> loggedIn(data.user("leaver"))).toList();
        for (int round = 0; round < 5; round++) {
            List<Long> sales = people.stream().map(person -> held(person, event, 2)).toList();

            List<ApiClient.Response> answers = allAtOnce(12, i -> () -> people.get(i).post("/api/sales/" + sales.get(i) + "/release", "{}"));

            assertThat(answers).as("no request may die of a deadlock").allMatch(a -> a.status() == 200);
            assertThat(data.seatsLeft(event)).isEqualTo(50);
        }
    }
}
