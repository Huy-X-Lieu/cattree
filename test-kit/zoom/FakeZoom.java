package io.github.huyxlieu.cattree;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A stand-in for Zoom that runs on your own computer. It knows the four calls that CatTree makes:
 * get a token, create a meeting, list the meetings, and register a person for a meeting.
 *
 * <p>Its three switches are the bad days of a real partner. Turn one on in a test before CatTree calls:
 * <ul>
 *   <li>{@link #busyAnswers} = 2: the next two calls about meetings get 429 with "Retry-After: 2".</li>
 *   <li>{@link #hangAfterCreate} = true: the next meeting is created, and its answer comes five seconds later.
 *       CatTree has given up by then. Does the meeting exist?</li>
 *   <li>{@link #tokensAreSlow} = true: a token takes half a second instead of a tenth.</li>
 * </ul>
 * Its counters say what CatTree really asked for, which is often not what you think.
 * Claude wrote this file.
 */
public class FakeZoom implements AutoCloseable {

    volatile int busyAnswers = 0;
    volatile boolean hangAfterCreate = false;
    volatile boolean tokensAreSlow = false;

    final AtomicInteger tokensGiven = new AtomicInteger();
    final AtomicInteger createCalls = new AtomicInteger();
    final AtomicInteger listCalls = new AtomicInteger();
    final AtomicInteger registerCalls = new AtomicInteger();

    /** Meeting id → what Zoom knows about it. */
    final Map<String, Map<String, Object>> meetings = new ConcurrentHashMap<>();

    /** Meeting id + email → the registrant. The same email gets the same link again, as with the real Zoom. */
    final Map<String, Map<String, Object>> registrants = new ConcurrentHashMap<>();

    private final AtomicInteger numbers = new AtomicInteger();
    private final String run = Long.toString(System.nanoTime(), 36);     // keeps the ids of two test runs apart
    private final JsonMapper json = new JsonMapper();
    private final HttpServer server;

    public FakeZoom(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/oauth/token", this::token);
        server.createContext("/v2/users/me/meetings", this::meetings);
        server.createContext("/v2/meetings/", this::register);
        server.start();
    }

    /** POST /oauth/token */
    private void token(HttpExchange exchange) throws IOException {
        pause(tokensAreSlow ? 500 : 100);
        answer(exchange, 200, Map.of("access_token", "token-" + tokensGiven.incrementAndGet(), "expires_in", 3600));
    }

    /** GET lists the meetings, and POST creates one. */
    private void meetings(HttpExchange exchange) throws IOException {
        if (busyAnswers > 0) {
            busyAnswers--;
            exchange.getResponseHeaders().set("Retry-After", "2");
            answer(exchange, 429, Map.of("code", 429, "message", "You have reached the maximum per-second rate limit."));
            return;
        }
        if (exchange.getRequestMethod().equals("GET")) {
            listCalls.incrementAndGet();
            answer(exchange, 200, Map.of("meetings", List.copyOf(meetings.values())));
            return;
        }
        createCalls.incrementAndGet();
        long id = 90_000_000_000L + numbers.incrementAndGet();
        Map<String, Object> meeting = new HashMap<>(body(exchange));
        meeting.put("id", id);
        meeting.put("join_url", "https://us02web.zoom.us/j/" + id);
        meetings.put(String.valueOf(id), meeting);
        if (hangAfterCreate) {
            hangAfterCreate = false;
            pause(5_000);
        }
        answer(exchange, 201, meeting);
    }

    /** POST /v2/meetings/{id}/registrants */
    private void register(HttpExchange exchange) throws IOException {
        registerCalls.incrementAndGet();
        String meetingId = exchange.getRequestURI().getPath().split("/")[3];
        Object email = body(exchange).get("email");
        Map<String, Object> registrant = registrants.computeIfAbsent(meetingId + " " + email, key -> {
            String id = run + "-" + numbers.incrementAndGet();
            return Map.of("registrant_id", id, "join_url", "https://us02web.zoom.us/w/" + meetingId + "?tk=" + id);
        });
        answer(exchange, 201, registrant);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> body(HttpExchange exchange) throws IOException {
        return json.readValue(exchange.getRequestBody().readAllBytes(), Map.class);
    }

    private void answer(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = json.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        try (exchange) {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } catch (IOException e) {
            // CatTree didn't wait for the answer
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
