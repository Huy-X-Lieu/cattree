package io.github.huyxlieu.cattree;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Puts rows straight into cattree_test, so a test never depends on the demo data or on another test.
 * Claude wrote this file.
 */
public class TestData {

    /** BCrypt of "password-1", made with strength 4 so that the tests stay fast. */
    static final String PASSWORD = "password-1";
    private static final String HASH = "$2a$04$Yfq0XaK7Ey7rPHCKB73oruDGtbE2xIWeIc70yH25In4xacwbX4J7e";

    private final JdbcTemplate jdbc;

    public TestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** A short text that no other test uses. */
    public static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public String user(String name) {
        return user(name, "USER");
    }

    public String admin(String name) {
        return user(name, "ADMIN");
    }

    /** Inserts an active user and returns the email. The password is always {@link #PASSWORD}. */
    private String user(String name, String role) {
        String email = unique(name) + "@cattree.test";
        insert("users", Map.of("email", email, "password_hash", HASH, "first_name", name, "last_name", "Tester",
                "role", role, "status", "ACTIVE"));
        return email;
    }

    /** A hall for 50,000 people that belongs to ownerId. */
    public long venue(long ownerId, String city) {
        return venue(ownerId, city, 50_000);
    }

    public long venue(long ownerId, String city, int capacity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("owner_id", ownerId);
        row.put("name", unique("Hall"));
        row.put("kind", "HALL");
        row.put("capacity", capacity);
        row.put("address_line1", "1 Test Street");
        row.put("city", city);
        row.put("region", "AZ");
        row.put("postal_code", "85701");
        row.put("country", "US");
        row.put("time_zone", "America/Phoenix");
        return insert("venues", row);
    }

    public long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    public EventRow event() {
        return new EventRow();
    }

    /** One event row. Every default makes it published, on sale and in the future. */
    public class EventRow {
        private final Map<String, Object> row = new LinkedHashMap<>();
        private String city = "Tucson";
        private Long owner;

        EventRow() {
            Instant now = Instant.now();
            String title = unique("Event");
            row.put("slug", title.toLowerCase());
            row.put("title", title);
            row.put("summary", "One line");
            row.put("description", "Made by a test.");
            row.put("category", "MUSIC");
            row.put("format", "IN_PERSON");
            row.put("time_zone", "America/Phoenix");
            row.put("organizer_name", "CatTree");
            starts(now.plusSeconds(30L * 24 * 3600));
            row.put("sales_start_at", utc(now.minusSeconds(3600)));
            row.put("max_per_order", 4);
            row.put("price_cents", 1500);
            row.put("currency", "USD");
            seats(50);
            row.put("status", "PUBLISHED");
        }

        public EventRow set(String column, Object value) {
            row.put(column, value instanceof Instant instant ? utc(instant) : value);
            return this;
        }

        public EventRow city(String city) {
            this.city = city;
            return this;
        }

        public EventRow owner(String email) {
            this.owner = userId(email);
            return this;
        }

        /** An online event has a join link instead of a venue. */
        public EventRow online(String joinUrl) {
            row.put("format", "ONLINE");
            row.put("join_url", joinUrl);
            return this;
        }

        public EventRow seats(int seats) {
            row.put("capacity", seats);
            row.put("seats_left", seats);
            return this;
        }

        /** Moves the doors, the start, the end and the end of sales together. */
        public EventRow starts(Instant startsAt) {
            row.put("doors_open_at", utc(startsAt.minusSeconds(1800)));
            row.put("starts_at", utc(startsAt));
            row.put("ends_at", utc(startsAt.plusSeconds(7200)));
            row.put("sales_end_at", utc(startsAt));
            return this;
        }

        public long save() {
            long ownerId = owner != null ? owner : userId(user("owner"));
            row.put("owner_id", ownerId);
            if (row.get("format").equals("IN_PERSON")) {
                row.put("venue_id", venue(ownerId, city));
            }
            return insert("events", row);
        }
    }

    public int seatsLeft(long eventId) {
        return jdbc.queryForObject("SELECT seats_left FROM events WHERE id = ?", Integer.class, eventId);
    }

    public String saleStatus(long saleId) {
        return jdbc.queryForObject("SELECT status FROM sales WHERE id = ?", String.class, saleId);
    }

    public int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private long insert(String table, Map<String, Object> values) {
        Map<String, Object> row = new LinkedHashMap<>(values);
        row.put("created_at", utc(Instant.now()));
        row.put("updated_at", utc(Instant.now()));
        String sql = "INSERT INTO " + table + " (" + String.join(", ", row.keySet()) + ") VALUES ("
                + "?, ".repeat(row.size() - 1) + "?)";
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            int i = 1;
            for (Object value : row.values()) {
                statement.setObject(i++, value);
            }
            return statement;
        }, key);
        return key.getKey().longValue();
    }
}
