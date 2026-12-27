package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Register, login, logout, "who am I", the profile, the password and the two guards. */
@Tag("acceptance")
@Tag("accounts")
class AccountsAcceptanceTest extends ApiTest {

    private static String registration(String email) {
        return "{\"firstName\":\"Test\",\"lastName\":\"User\",\"email\":\"" + email + "\",\"password\":\"test12345\"}";
    }

    private static String login(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    @Test
    void registerCreatesAUserAndLogsThemIn() {
        String email = TestData.unique("new") + "@cattree.test";
        ApiClient client = visitor();

        ApiClient.Response created = client.post("/api/register", registration(email));

        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        assertThat(created.<String>json("$.email")).isEqualTo(email);
        assertThat(created.<String>json("$.role")).isEqualTo("USER");
        assertThat(client.get("/api/me").<Boolean>json("$.loggedIn")).isTrue();
        assertThat(created.body()).doesNotContain("password");
    }

    @Test
    void aRoleInTheBodyIsIgnored() {
        String email = TestData.unique("sneaky") + "@cattree.test";
        String body = registration(email).replace("}", ",\"role\":\"ADMIN\"}");

        assertThat(visitor().post("/api/register", body).<String>json("$.role")).isEqualTo("USER");
        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE email = ?", String.class, email)).isEqualTo("USER");
    }

    @Test
    void theSameEmailInAnotherLetterCaseIsTaken() {
        String email = TestData.unique("twice") + "@cattree.test";
        visitor().post("/api/register", registration(email));

        assertError(visitor().post("/api/register", registration(email.toUpperCase())), 409, "EMAIL_TAKEN");
    }

    @Test
    void twoRegistrationsAtOnceCreateOneAccount() throws Exception {
        String email = TestData.unique("race") + "@cattree.test";

        List<Integer> statuses = allAtOnce(8, i -> () -> visitor().post("/api/register", registration(email)).status());

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(7);
    }

    @Test
    void badInputNamesTheField() {
        String good = registration(TestData.unique("bad") + "@cattree.test");

        assertField(good.replace("\"Test\"", "\"  \""), "firstName");
        assertField(registration("not-an-email"), "email");
        assertField(good.replace("test12345", "short12"), "password");
        assertField(good.replace("}", ",\"phone\":\"555\"}"), "phone");
        assertThat(visitor().post("/api/register", good.replaceFirst("\"email\":\"[^\"]*\"", "\"email\":{\"\\$gt\":\"\"}")).status()).isEqualTo(400);
        assertThat(visitor().post("/api/register", "this is not JSON").status()).isEqualTo(400);
    }

    private void assertField(String body, String field) {
        ApiClient.Response response = visitor().post("/api/register", body);
        assertError(response, 400, "VALIDATION");
        assertThat(response.<List<String>>json("$.errors[*].field")).as(response.toString()).contains(field);
    }

    @Test
    void aFailedLoginNeverSaysWhy() {
        String disabled = data.user("disabled");
        jdbc.update("UPDATE users SET status = 'DISABLED' WHERE email = ?", disabled);
        String active = data.user("active");

        ApiClient.Response unknown = visitor().post("/api/login", login("nobody@cattree.test", TestData.PASSWORD));
        ApiClient.Response wrong = visitor().post("/api/login", login(active, "wrong-password"));
        ApiClient.Response off = visitor().post("/api/login", login(disabled, TestData.PASSWORD));

        for (ApiClient.Response response : List.of(unknown, wrong, off)) {
            assertError(response, 401, "BAD_CREDENTIALS");
            assertThat(response.body()).as("all three answers are the same").isEqualTo(unknown.body());
        }
    }

    @Test
    void theSessionIdChangesAtLogin() {
        String email = data.user("session");
        ApiClient client = visitor();
        client.post("/api/login", login(email, TestData.PASSWORD));
        String first = session(client);
        client.post("/api/login", login(email, TestData.PASSWORD));

        assertThat(first).isNotNull();
        assertThat(session(client)).isNotNull().isNotEqualTo(first);
    }

    /** Tomcat calls the cookie JSESSIONID; Spring Session (Day 11) calls it SESSION unless you say otherwise. */
    private static String session(ApiClient client) {
        return client.cookie("JSESSIONID") != null ? client.cookie("JSESSIONID") : client.cookie("SESSION");
    }

    @Test
    void logoutEndsTheSession() {
        ApiClient client = loggedIn(data.user("leaver"));

        assertThat(client.post("/api/logout", "{}").status()).isEqualTo(200);
        assertThat(client.get("/api/me").<Boolean>json("$.loggedIn")).isFalse();
        assertError(client.get("/api/me/profile"), 401, "NOT_LOGGED_IN");
    }

    @Test
    void aProfileEditChangesNamesAndPhoneOnly() {
        String email = data.user("profile");
        ApiClient client = loggedIn(email);

        ApiClient.Response edited = client.put("/api/me/profile",
                "{\"firstName\":\"Tess\",\"lastName\":\"New\",\"phone\":\"+15205550123\",\"email\":\"x@cattree.test\",\"role\":\"ADMIN\"}");

        assertThat(edited.status()).as(edited.toString()).isEqualTo(200);
        assertThat(edited.<String>json("$.firstName")).isEqualTo("Tess");
        assertThat(edited.<String>json("$.phone")).isEqualTo("+15205550123");
        assertThat(edited.<String>json("$.email")).isEqualTo(email);
        assertThat(client.get("/api/me").<String>json("$.role")).isEqualTo("USER");
        assertError(client.put("/api/me/profile", "{\"firstName\":\"\",\"lastName\":\"New\"}"), 400, "VALIDATION");
    }

    @Test
    void aPasswordChangeNeedsTheCurrentPassword() {
        String email = data.user("changer");
        ApiClient client = loggedIn(email);

        assertError(client.post("/api/me/password", "{\"currentPassword\":\"wrong\",\"newPassword\":\"new-pass-123\"}"), 400, "WRONG_PASSWORD");
        assertThat(client.post("/api/me/password",
                "{\"currentPassword\":\"" + TestData.PASSWORD + "\",\"newPassword\":\"new-pass-123\"}").status()).isEqualTo(200);
        assertError(visitor().post("/api/login", login(email, TestData.PASSWORD)), 401, "BAD_CREDENTIALS");
        assertThat(visitor().post("/api/login", login(email, "new-pass-123")).status()).isEqualTo(200);
    }

    @Test
    void theGuardsAnswer401Then403() {
        assertError(visitor().get("/api/admin/events"), 401, "NOT_LOGGED_IN");
        assertError(visitor().get("/api/me/profile"), 401, "NOT_LOGGED_IN");
        assertError(loggedIn(data.user("plain")).get("/api/admin/events"), 403, "FORBIDDEN");
        assertThat(loggedIn(data.admin("boss")).get("/api/admin/events").status()).isEqualTo(200);
        assertThat(visitor().get("/api/me").<Boolean>json("$.loggedIn")).isFalse();
    }
}
