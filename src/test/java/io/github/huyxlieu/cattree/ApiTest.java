package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** What the acceptance tests share: the running app, a database helper and a way to log in. Claude wrote this file. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "cattree.demo-data=false")
@ActiveProfiles("test")
abstract class ApiTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    TestData data;

    @BeforeEach
    void setUpData() {
        data = new TestData(jdbc);
    }

    ApiClient visitor() {
        return new ApiClient(port);
    }

    ApiClient loggedIn(String email) {
        ApiClient client = visitor();
        ApiClient.Response login = client.post("/api/login",
                "{\"email\":\"" + email + "\",\"password\":\"" + TestData.PASSWORD + "\"}");
        assertThat(login.status()).as("login as %s: %s", email, login).isEqualTo(200);
        return client;
    }

    void assertError(ApiClient.Response response, int status, String code) {
        assertThat(response.status()).as(response.toString()).isEqualTo(status);
        assertThat(response.contentType()).startsWith("application/problem+json");
        assertThat(response.code()).as(response.toString()).isEqualTo(code);
    }

    /** Runs every call at the same instant, each on its own thread, and returns the answers. */
    static <T> List<T> allAtOnce(int threads, java.util.function.IntFunction<Callable<T>> calls) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<T>> futures = IntStream.range(0, threads).mapToObj(calls).map(call -> pool.submit(() -> {
                start.await();
                return call.call();
            })).toList();
            start.countDown();
            List<T> results = new java.util.ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
