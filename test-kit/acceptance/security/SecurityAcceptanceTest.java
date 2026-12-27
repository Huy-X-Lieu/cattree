package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Sessions that survive a restart, rights that are fresh on every request, and a write that needs its token. */
@Tag("acceptance")
@Tag("security")
class SecurityAcceptanceTest extends ApiTest {

    @Test
    void theSessionLivesInTheDatabase() {
        int before = data.count("SELECT COUNT(*) FROM SPRING_SESSION");
        loggedIn(data.user("session"));
        assertThat(data.count("SELECT COUNT(*) FROM SPRING_SESSION")).isGreaterThan(before);
    }

    @Test
    void aVeryLongEmailCanLogIn() {
        String email = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(60) + ".test";
        jdbc.update("DELETE FROM users WHERE email = ?", email);
        ApiClient.Response created = visitor().post("/api/register", "{\"firstName\":\"Long\",\"lastName\":\"Name\",\"email\":\"" + email + "\",\"password\":\"password-1\"}");
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
    }

    @Test
    void aDisabledOrDemotedAccountLosesAccessOnItsNextRequest() {
        String email = data.admin("will");
        ApiClient will = loggedIn(email);
        assertThat(will.get("/api/admin/events").status()).isEqualTo(200);

        jdbc.update("UPDATE users SET role = 'USER' WHERE email = ?", email);
        assertError(will.get("/api/admin/events"), 403, "FORBIDDEN");
        jdbc.update("UPDATE users SET status = 'DISABLED' WHERE email = ?", email);
        assertError(will.get("/api/me/profile"), 401, "NOT_LOGGED_IN");
    }

    @Test
    void aWriteWithoutTheCsrfTokenIsRefused() {
        String email = data.user("victim");
        ApiClient victim = loggedIn(email);
        ApiClient.Response forged = victim.postWithoutToken("/api/logout", "{}");
        assertError(forged, 403, "FORBIDDEN");
        assertThat(victim.get("/api/me").<Boolean>json("$.loggedIn")).isTrue();
    }
}
