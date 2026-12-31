package io.github.huyxlieu.cattree;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The public event list and one event. Every test uses its own city, so other rows never disturb it. */
@Tag("acceptance")
@Tag("catalog")
class CatalogAcceptanceTest extends ApiTest {

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private String city;

    private ApiClient.Response list(String more) {
        ApiClient.Response response = visitor().get("/api/events?city=" + city + more);
        assertThat(response.status()).as(response.toString()).isEqualTo(200);
        return response;
    }

    @Test
    void theListShowsOnlyPublishedEventsThatHaveNotEndedSoonestFirst() {
        city = TestData.unique("City");
        Instant now = Instant.now();
        long later = data.event().city(city).starts(now.plusSeconds(20 * 86400)).save();
        long sooner = data.event().city(city).starts(now.plusSeconds(10 * 86400)).save();
        long running = data.event().city(city).starts(now.minusSeconds(600)).save();
        data.event().city(city).starts(now.minusSeconds(3 * 86400)).save();
        data.event().city(city).set("status", "DRAFT").save();
        data.event().city(city).set("status", "CANCELLED").save();

        List<Integer> ids = list("").json("$.items[*].id");

        assertThat(ids).containsExactly((int) running, (int) sooner, (int) later);
    }

    @Test
    void theListAnswersOnePageAtATime() {
        city = TestData.unique("City");
        for (int i = 0; i < 5; i++) {
            data.event().city(city).starts(Instant.now().plusSeconds((i + 1) * 86400L)).save();
        }

        ApiClient.Response last = list("&page=2&size=2");

        assertThat(last.<List<Object>>json("$.items")).hasSize(1);
        assertThat(last.<Integer>json("$.page")).isEqualTo(2);
        assertThat(last.<Integer>json("$.size")).isEqualTo(2);
        assertThat(last.<Integer>json("$.totalItems")).isEqualTo(5);
        assertThat(last.<Integer>json("$.totalPages")).isEqualTo(3);
        assertThat(list("&size=500").<Integer>json("$.size")).as("size is capped at 50").isEqualTo(50);
        assertError(visitor().get("/api/events?page=-1"), 400, "VALIDATION");
        assertError(visitor().get("/api/events?page=2147483647&size=50"), 400, "VALIDATION");
        ApiClient.Response nothing = visitor().get("/api/events?size=0");
        assertError(nothing, 400, "VALIDATION");
        assertThat(nothing.<List<String>>json("$.errors[*].field")).as("the answer names what's wrong").containsExactly("size");
    }

    @Test
    void theFiltersNarrowTheList() {
        city = TestData.unique("City");
        long jazz = data.event().city(city).set("title", "Winter Jazz Night").save();
        long talk = data.event().city(city).set("title", "How Cats Land").set("category", "TALK").save();

        assertThat(list("&category=TALK").<List<Integer>>json("$.items[*].id")).containsExactly((int) talk);
        assertThat(list("&q=jazz").<List<Integer>>json("$.items[*].id")).as("q ignores letter case").containsExactly((int) jazz);
        assertThat(list("&q=zzzz").<Integer>json("$.totalItems")).isZero();
        assertThat(visitor().get("/api/events?category=JAZZ").status()).isEqualTo(400);
    }

    /** The Spec's twelve. A column that's too short refuses the longest word, and an enum that lacks one answers 400. */
    @Test
    void everyCategoryFitsIntoTheTableAndFiltersTheList() {
        city = TestData.unique("City");
        for (String category : List.of("CAREER_FAIR", "INFO_SESSION", "WORKSHOP", "INTERVIEW_PRACTICE", "NETWORKING", "HACKATHON",
                "TALK", "MUSIC", "SPORTS", "THEATER", "COMEDY", "OTHER")) {
            long id = data.event().city(city).set("category", category).save();

            ApiClient.Response only = list("&category=" + category);

            assertThat(only.<List<Integer>>json("$.items[*].id")).as(category).containsExactly((int) id);
            assertThat(only.<String>json("$.items[0].category")).isEqualTo(category);
        }
    }

    @Test
    void theListCostsAtMostTwoQueries() {
        city = TestData.unique("City");
        for (int i = 0; i < 6; i++) {
            data.event().city(city).save();
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        long fewest = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {        // from Day 8 on, the sweeper may add a query of its own to one of the counts
            statistics.clear();
            list("&size=5");
            fewest = Math.min(fewest, statistics.getPrepareStatementCount());
        }

        assertThat(fewest).as("one query for the page and one for the total").isLessThanOrEqualTo(2);
    }

    @Test
    void oneEventComesWithItsVenueAndItsSaleState() {
        city = TestData.unique("City");
        long id = data.event().city(city).set("title", "Test Night").save();

        ApiClient.Response event = visitor().get("/api/events/" + id);

        assertThat(event.status()).as(event.toString()).isEqualTo(200);
        assertThat(event.<String>json("$.title")).isEqualTo("Test Night");
        assertThat(event.<String>json("$.saleState")).isEqualTo("ON_SALE");
        assertThat(event.<String>json("$.venue.city")).isEqualTo(city);
        assertThat(event.<String>json("$.venue.timeZone")).isEqualTo("America/Phoenix");
        assertThat(event.<Integer>json("$.seatsLeft")).isEqualTo(50);
    }

    @Test
    void anOnlineEventIsInTheListWithoutAVenue() {
        String word = TestData.unique("Zoomnight");
        long online = data.event().online("https://zoom.us/j/1?pwd=secret").set("title", word).save();
        long hall = data.event().set("title", word).save();

        assertThat(visitor().get("/api/events?q=" + word).<List<Integer>>json("$.items[*].id")).containsExactlyInAnyOrder((int) online, (int) hall);
        assertThat(visitor().get("/api/events?size=1&q=" + word).<Integer>json("$.totalItems")).as("the total counts the online event, too").isEqualTo(2);
        ApiClient.Response onlyOnline = visitor().get("/api/events?format=ONLINE&q=" + word);
        assertThat(onlyOnline.<List<Integer>>json("$.items[*].id")).containsExactly((int) online);
        assertThat(onlyOnline.<List<Object>>json("$.items[*].city")).containsOnlyNulls();
        assertThat(onlyOnline.body()).doesNotContain("secret");
        assertThat(visitor().get("/api/events/" + online).<Object>json("$.venue")).isNull();
    }

    @Test
    void timesAreUtcInTheDatabaseAndInTheJson() {
        Instant start = Instant.parse("2031-03-01T02:00:00Z");
        long id = data.event().starts(start).save();

        assertThat(visitor().get("/api/events/" + id).<String>json("$.startsAt")).isEqualTo("2031-03-01T02:00:00Z");
    }

    @Test
    void aHiddenOrMissingEventAnswers404() {
        long draft = data.event().set("status", "DRAFT").save();
        long cancelled = data.event().set("status", "CANCELLED").save();

        for (Object id : List.of(draft, cancelled, 999_999_999L, "abc")) {
            assertError(visitor().get("/api/events/" + id), 404, "EVENT_NOT_FOUND");
        }
    }
}
