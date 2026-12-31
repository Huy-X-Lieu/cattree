package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.within;

/**
 * CAT-11. Calls your loader the way a start of CatTree does, and compares every row with demo/demo-data.json.
 * It empties the database cattree_test first, and it never touches cattree. Claude wrote this file.
 */
@Tag("acceptance")
@Tag("demo")
@TestPropertySource(properties = "cattree.demo-data=true")
class DemoDataAcceptanceTest extends ApiTest {

    @Autowired
    ApplicationContext app;

    @Autowired
    PasswordEncoder passwordEncoder;

    private final JsonNode file = JsonMapper.shared().readTree(Path.of("demo/demo-data.json").toFile());

    @BeforeEach
    void startWithAnEmptyDatabase() {
        empty(this);
    }

    @AfterEach
    void leaveNothingBehind() {
        empty(this);
    }

    @Test
    void anEmptyDatabaseGetsTwentyUsersFourVenuesAndEighteenEvents() throws Exception {
        start(app);

        assertThat(counts(this)).as("users, venues, events").containsExactly(20, 4, 18);
    }

    @Test
    void everyUserIsInTheTableAndNoPasswordIs() throws Exception {
        start(app);

        for (JsonNode user : file.get("users")) {
            String email = user.get("email").asString();
            Map<String, Object> row = row("SELECT * FROM users WHERE email = ?", email);
            same(row, "first_name", user.get("firstName"), email);
            same(row, "last_name", user.get("lastName"), email);
            same(row, "phone", user.get("phone"), email);
            same(row, "role", user.get("role"), email);
            assertThat(row.get("status")).as("users.status of %s", email).isEqualTo("ACTIVE");
            assertThat((String) row.get("password_hash")).as("users.password_hash of %s", email).startsWith("$2").hasSize(60);
            assertThat(row.get("last_login_at")).as("users.last_login_at of %s", email).isNull();
            isNow(row, "created_at", email);
            isNow(row, "updated_at", email);
        }
        for (String name : List.of("alice", "dana", "admin")) {
            String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, name + "@cattree.test");
            assertThat(passwordEncoder.matches(name + "12345", hash)).as("%s can log in with %s12345", name, name).isTrue();
        }
    }

    @Test
    void everyVenueIsInTheTableAndBelongsToItsOwner() throws Exception {
        start(app);

        for (JsonNode venue : file.get("venues")) {
            String name = venue.get("name").asString();
            Map<String, Object> row = row("SELECT v.*, u.email AS owner FROM venues v JOIN users u ON u.id = v.owner_id WHERE v.name = ?", name);
            same(row, "owner", venue.get("owner"), name);
            same(row, "kind", venue.get("kind"), name);
            same(row, "capacity", venue.get("capacity"), name);
            same(row, "address_line1", venue.get("addressLine1"), name);
            same(row, "address_line2", venue.get("addressLine2"), name);
            same(row, "city", venue.get("city"), name);
            same(row, "region", venue.get("region"), name);
            same(row, "postal_code", venue.get("postalCode"), name);
            same(row, "country", venue.get("country"), name);
            same(row, "time_zone", venue.get("timeZone"), name);
        }
    }

    @Test
    void everyEventIsInTheTableAndOnSale() throws Exception {
        start(app);

        for (JsonNode event : file.get("events")) {
            String slug = event.get("slug").asString();
            Map<String, Object> row = event(slug);
            same(row, "owner", event.get("owner"), slug);
            same(row, "venue", event.get("venue"), slug);
            same(row, "title", event.get("title"), slug);
            same(row, "summary", event.get("summary"), slug);
            same(row, "description", event.get("description"), slug);
            same(row, "category", event.get("category"), slug);
            same(row, "format", event.get("format"), slug);
            same(row, "time_zone", event.get("timeZone"), slug);
            same(row, "join_url", event.get("joinUrl"), slug);
            same(row, "organizer_name", event.get("organizerName"), slug);
            same(row, "min_age", event.get("minAge"), slug);
            same(row, "max_per_order", event.get("maxPerOrder"), slug);
            same(row, "price_cents", event.get("priceCents"), slug);
            same(row, "capacity", event.get("capacity"), slug);
            assertThat(row.get("seats_left")).as("events.seats_left of %s: nobody has bought anything yet", slug).isEqualTo(row.get("capacity"));
            assertThat(row.get("currency")).as("events.currency of %s", slug).isEqualTo("USD");
            assertThat(row.get("status")).as("events.status of %s", slug).isEqualTo("PUBLISHED");
            isNow(row, "published_at", slug);
            isNow(row, "created_at", slug);
            isNow(row, "updated_at", slug);
            assertThat(row.get("cancelled_at")).as("events.cancelled_at of %s", slug).isNull();
        }
    }

    @Test
    void everyClockIsRight() throws Exception {
        List<Instant> before = file.get("events").valueStream().map(DemoDataAcceptanceTest::startsAt).toList();
        start(app);

        int i = 0;
        for (JsonNode event : file.get("events")) {
            String slug = event.get("slug").asString();
            Map<String, Object> row = event(slug);
            Instant starts = instant(row, "starts_at", slug);
            assertThat(starts).as("events.starts_at of %s: %s days from today, at %s in %s", slug, event.get("startsInDays"),
                    event.get("startsAt").asString(), event.get("timeZone").asString()).isIn(before.get(i++), startsAt(event));
            assertThat(instant(row, "doors_open_at", slug)).as("events.doors_open_at of %s", slug)
                    .isEqualTo(starts.minus(Duration.ofMinutes(event.get("doorsMinutesBefore").asInt())));
            assertThat(instant(row, "ends_at", slug)).as("events.ends_at of %s", slug)
                    .isEqualTo(starts.plus(Duration.ofMinutes(event.get("minutes").asInt())));
            assertThat(instant(row, "sales_end_at", slug)).as("events.sales_end_at of %s: sales end at the start", slug).isEqualTo(starts);
            assertThat(instant(row, "sales_start_at", slug)).as("events.sales_start_at of %s: now, and %s days", slug, event.get("salesOpenInDays"))
                    .isCloseTo(Instant.now().plus(Duration.ofDays(event.get("salesOpenInDays").asInt())), within(Duration.ofMinutes(5)));
        }
    }

    @Test
    void aSecondStartChangesNothing() throws Exception {
        start(app);
        List<Map<String, Object>> once = jdbc.queryForList("SELECT id, email, password_hash FROM users ORDER BY id");

        start(app);

        assertThat(counts(this)).as("users, venues, events after the second start").containsExactly(20, 4, 18);
        assertThat(jdbc.queryForList("SELECT id, email, password_hash FROM users ORDER BY id")).isEqualTo(once);
    }

    /** The table refuses the last event of the file. Whatever went in before it has to go again. */
    @Test
    void whenTheLastEventFailsNothingStays() {
        String last = file.get("events").get(file.get("events").size() - 1).get("slug").asString();
        jdbc.execute("ALTER TABLE events ADD CONSTRAINT chk_kit_trouble CHECK (slug <> '" + last + "')");
        try {
            Throwable trouble = catchThrowable(() -> start(app));

            assertThat(trouble).as("the loader may not swallow the exception").isNotNull();
            assertThat(trouble).as("the load has to come as far as the last event").rootCause().hasMessageContaining("chk_kit_trouble");
            assertThat(counts(this)).as("users, venues, events after a load that failed").containsExactly(0, 0, 0);
        } finally {
            jdbc.execute("ALTER TABLE events DROP CHECK chk_kit_trouble");
        }
    }

    // ---- helpers, which DemoDataIsOffAcceptanceTest uses as well

    /** Spring Boot calls every runner once at each start. This calls the one in your package demo. */
    static void start(ApplicationContext app) throws Exception {
        for (CommandLineRunner runner : app.getBeansOfType(CommandLineRunner.class).values()) {
            if (inDemo(runner)) runner.run();
        }
        for (ApplicationRunner runner : app.getBeansOfType(ApplicationRunner.class).values()) {
            if (inDemo(runner)) runner.run(new DefaultApplicationArguments());
        }
    }

    private static boolean inDemo(Object bean) {
        return bean.getClass().getPackageName().equals("io.github.huyxlieu.cattree.demo");
    }

    static List<Integer> counts(ApiTest test) {
        return List.of("users", "venues", "events").stream()
                .map(table -> test.jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).toList();
    }

    static void empty(ApiTest test) {
        assertThat(test.jdbc.queryForObject("SELECT DATABASE()", String.class)).as("only the test database may be emptied").isEqualTo("cattree_test");
        List<String> tables = test.jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()"
                + " AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'", String.class);
        test.jdbc.execute((java.sql.Connection connection) -> {
            try (java.sql.Statement sql = connection.createStatement()) {
                sql.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String table : tables) sql.execute("DELETE FROM `" + table + "`");
                sql.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });
    }

    private Map<String, Object> row(String sql, String key) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, key);
        assertThat(rows).as("rows for “%s”", key).hasSize(1);
        return rows.get(0);
    }

    private Map<String, Object> event(String slug) {
        return row("SELECT e.*, u.email AS owner, v.name AS venue FROM events e JOIN users u ON u.id = e.owner_id"
                + " LEFT JOIN venues v ON v.id = e.venue_id WHERE e.slug = ?", slug);
    }

    private static void same(Map<String, Object> row, String column, JsonNode expected, String whose) {
        Object wanted = expected.isNull() ? null : expected.isInt() ? (Object) expected.asInt() : expected.asString();
        assertThat(row.get(column)).as("%s of %s", column, whose).isEqualTo(wanted);
    }

    private static Instant instant(Map<String, Object> row, String column, String whose) {
        assertThat(row.get(column)).as("%s of %s", column, whose).isNotNull();
        return ((LocalDateTime) row.get(column)).toInstant(ZoneOffset.UTC);
    }

    private static void isNow(Map<String, Object> row, String column, String whose) {
        assertThat(instant(row, column, whose)).as("%s of %s, in UTC", column, whose).isCloseTo(Instant.now(), within(Duration.ofMinutes(5)));
    }

    private static Instant startsAt(JsonNode event) {
        ZoneId zone = ZoneId.of(event.get("timeZone").asString());
        return LocalDate.now(zone).plusDays(event.get("startsInDays").asInt()).atTime(LocalTime.parse(event.get("startsAt").asString())).atZone(zone).toInstant();
    }
}
