package io.github.huyxlieu.cattree;

import com.jayway.jsonpath.JsonPath;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calls the running app over real HTTP, the way a browser does.
 * It keeps the cookies the app sets, so a login holds for the calls after it.
 * Before its first write it loads /api/me, the way a page does before you can click anything on it.
 * From Day 10 on, that answer sets an XSRF-TOKEN cookie, and every write sends it back in a header.
 * Claude wrote this file; later days add to it.
 */
public class ApiClient {

    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private boolean pageLoaded;

    public ApiClient(int port) {
        this("http://localhost:" + port);
    }

    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public Response get(String path) {
        return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).GET());
    }

    public Response post(String path, String json) {
        return write("POST", path, json, Map.of());
    }

    public Response post(String path, String json, Map<String, String> headers) {
        return write("POST", path, json, headers);
    }

    /** What a forged request looks like: the browser adds the cookies, but the attacker can't read the token. */
    public Response postWithoutToken(String path, String json) {
        return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)));
    }

    public Response put(String path, String json) {
        return write("PUT", path, json, Map.of());
    }

    public Response delete(String path) {
        return send(withToken(HttpRequest.newBuilder(URI.create(baseUrl + path)).DELETE()));
    }

    /** Sends one file as multipart/form-data, in a part named "file". */
    public Response upload(String path, String fileName, String contentType, byte[] bytes) {
        String boundary = "cattree-test-boundary";
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
                + "\"\r\nContent-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        return send(withToken(HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArrays(List.of(head, bytes, tail)))));
    }

    /** The value of a cookie the app has set, or null if there is none. */
    public String cookie(String name) {
        return cookies.get(name);
    }

    private Response write(String method, String path, String json, Map<String, String> headers) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json));
        headers.forEach(request::header);
        return send(withToken(request));
    }

    private HttpRequest.Builder withToken(HttpRequest.Builder request) {
        if (!pageLoaded) {
            pageLoaded = true;
            get("/api/me");
        }
        String token = cookies.get("XSRF-TOKEN");
        return token == null ? request : request.header("X-XSRF-TOKEN", token);
    }

    private Response send(HttpRequest.Builder request) {
        if (!cookies.isEmpty()) {
            request.header("Cookie", cookies.entrySet().stream()
                    .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                    .collect(Collectors.joining("; ")));
        }
        try {
            HttpResponse<byte[]> response = http.send(
                    request.timeout(Duration.ofSeconds(30)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            remember(response.headers().allValues("Set-Cookie"));
            return new Response(response.statusCode(), response.headers(), response.body());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private void remember(List<String> setCookieHeaders) {
        for (String header : setCookieHeaders) {
            String pair = header.split(";", 2)[0];
            int equals = pair.indexOf('=');
            if (equals < 1) {
                continue;
            }
            String name = pair.substring(0, equals).trim();
            String value = pair.substring(equals + 1).trim();
            boolean deleted = value.isEmpty() || header.toLowerCase(Locale.ROOT).contains("max-age=0");
            if (deleted) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
    }

    /** One answer from the app: its status, its headers and its body. */
    public record Response(int status, HttpHeaders headers, byte[] bytes) {

        public String body() {
            return new String(bytes, StandardCharsets.UTF_8);
        }

        public String contentType() {
            return header("Content-Type");
        }

        /** The value of one header, or an empty string if the answer doesn't have it. */
        public String header(String name) {
            return headers.firstValue(name).orElse("");
        }

        /** Reads one value from a JSON body, such as json("$.ok"). */
        public <T> T json(String path) {
            return JsonPath.read(body(), path);
        }

        /** The "code" of an error answer, or null if it has none. */
        public String code() {
            Map<String, Object> error = JsonPath.read(body(), "$");
            return (String) error.get("code");
        }

        @Override
        public String toString() {
            return status + " " + (contentType().startsWith("image/") ? bytes.length + " bytes" : body());
        }
    }
}
