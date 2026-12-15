package com.campusflow.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end API tests against a real PostgreSQL with Flyway migrations, row-level security and the demo seed.
 * <p>
 * Database: set CF_TEST_JDBC_URL (+ CF_TEST_DB_USER / CF_TEST_DB_PASSWORD) to use an existing, empty database owned by a
 * non-superuser role; otherwise a postgres:17-alpine Testcontainer is started (Docker required).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "campusflow.demo.enabled=true", "campusflow.demo.seed-on-startup=true", "campusflow.redis.enabled=false",
        "campusflow.storage.local-dir=target/it-uploads", "management.health.redis.enabled=false"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.MethodName.class)
class CampusFlowIntegrationTest {
    static final String PASSWORD = "CampusFlow@Demo1";
    static PostgreSQLContainer postgres;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        String url = System.getenv("CF_TEST_JDBC_URL");
        if (url != null && !url.isBlank()) {
            r.add("spring.datasource.url", () -> url);
            r.add("spring.datasource.username", () -> System.getenv().getOrDefault("CF_TEST_DB_USER", "campusflow"));
            r.add("spring.datasource.password", () -> System.getenv().getOrDefault("CF_TEST_DB_PASSWORD", "campusflow"));
            return;
        }
        postgres = new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("campusflow_it").withInitScript("it-init.sql");
        postgres.start();
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", () -> "cf_app");
        r.add("spring.datasource.password", () -> "cf_app");
    }

    @Value("${local.server.port}") int port;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = JsonMapper.builder().build();
    String admin, principal, hr, teacher, parent, kaveriAdmin;

    record Res(int status, JsonNode body) {}

    Res call(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        JsonNode n = r.body() == null || r.body().isBlank() || !r.body().trim().matches("^[\\[{].*") ? null : json.readTree(r.body());
        return new Res(r.statusCode(), n);
    }

    Res login(String email, String password) throws Exception {
        return call("POST", "/auth/login", null, java.util.Map.of("email", email, "password", password));
    }

    String token(String email) throws Exception {
        Res r = login(email, PASSWORD);
        assertThat(r.status()).as("login " + email).isEqualTo(200);
        return r.body().get("accessToken").asText();
    }

    @BeforeAll
    void signIn() throws Exception {
        admin = token("admin@sunrise.test");
        principal = token("principal@sunrise.test");
        hr = token("hr@sunrise.test");
        teacher = token("teacher@sunrise.test");
        parent = token("parent@sunrise.test");
        kaveriAdmin = token("admin@kaveri.test");
    }

    @Test
    void a_unauthenticatedRequestsAreRejected() throws Exception {
        assertThat(call("GET", "/students", null, null).status()).isEqualTo(401);
        assertThat(call("GET", "/students", "not-a-jwt", null).status()).isEqualTo(401);
    }

    @Test
    void b_wrongPasswordsLockTheAccount() throws Exception {
        String victim = "library@sunrise.test";
        for (int i = 0; i < 5; i++) assertThat(login(victim, "wrong-password-" + i).status()).isEqualTo(401);
        // even the correct password is refused while the lockout lasts
        assertThat(login(victim, PASSWORD).status()).isNotEqualTo(200);
    }

    @Test
    void c_tenantIsolationHidesOtherInstitutionsRecords() throws Exception {
        String svpsStudent = call("GET", "/students?size=1", admin, null).body().get("items").get(0).get("id").asText();
        assertThat(call("GET", "/students/" + svpsStudent, admin, null).status()).isEqualTo(200);
        assertThat(call("GET", "/students/" + svpsStudent, kaveriAdmin, null).status()).isEqualTo(404);
        List<String> kaveriIds = new ArrayList<>();
        call("GET", "/students?size=500", kaveriAdmin, null).body().get("items").forEach(s -> kaveriIds.add(s.get("id").asText()));
        assertThat(kaveriIds).isNotEmpty().doesNotContain(svpsStudent);
    }

    @Test
    void d_permissionsAreEnforcedOnTheServer() throws Exception {
        assertThat(call("GET", "/payroll/runs", teacher, null).status()).isEqualTo(403);
        assertThat(call("GET", "/access/matrix", teacher, null).status()).isEqualTo(403);
        assertThat(call("GET", "/payroll/runs", hr, null).status()).isEqualTo(200);
    }

    @Test
    void e_parentSeesOnlyTheirOwnChildren() throws Exception {
        JsonNode kids = call("GET", "/students/my-children", parent, null).body();
        assertThat(kids.size()).isGreaterThan(0);
        String other = call("GET", "/students?size=200", admin, null).body().get("items").valueStream()
                .map(s -> s.get("id").asText())
                .filter(id -> kids.valueStream().noneMatch(k -> k.get("id").asText().equals(id)))
                .findFirst().orElseThrow();
        assertThat(call("GET", "/fees/students/" + other, parent, null).status()).isIn(403, 404);
    }

    @Test
    void f_paymentIsSettledOnceAndSupersededOrdersCannotBePaid() throws Exception {
        String child = call("GET", "/students/my-children", parent, null).body().get(0).get("id").asText();
        String line = call("GET", "/fees/students/" + child, parent, null).body().get("lines").valueStream()
                .filter(l -> l.get("outstanding").asDouble() > 0).findFirst().orElseThrow().get("id").asText();
        var order = java.util.Map.of("studentId", child, "lineIds", List.of(line), "method", "UPI");
        String first = call("POST", "/payments/orders", parent, order).body().get("id").asText();
        Res second = call("POST", "/payments/orders", parent, order);
        assertThat(second.status()).isEqualTo(200);
        String secondId = second.body().get("id").asText();
        assertThat(call("GET", "/payments/orders/" + first, parent, null).body().get("status").asText()).isEqualTo("EXPIRED");

        var success = java.util.Map.of("outcome", "SUCCESS", "method", "UPI");
        assertThat(call("POST", "/payments/orders/" + secondId + "/sandbox-simulate", parent, success).body().get("status").asText()).isEqualTo("settled");
        assertThat(call("POST", "/payments/orders/" + secondId + "/sandbox-simulate", parent, success).body().get("status").asText()).isEqualTo("already-paid");
        assertThat(call("POST", "/payments/orders/" + first + "/sandbox-simulate", parent, success).status()).isEqualTo(409);

        JsonNode after = call("GET", "/fees/students/" + child, parent, null).body();
        JsonNode paidLine = after.get("lines").valueStream().filter(l -> l.get("id").asText().equals(line)).findFirst().orElseThrow();
        assertThat(paidLine.get("outstanding").asDouble()).isZero();
    }

    @Test
    void g_payrollNeedsAnIndependentApproverAndLocksAfterApproval() throws Exception {
        LocalDate month = LocalDate.of(2026, 6, 1);
        Res created = call("POST", "/payroll/runs", admin, java.util.Map.of("year", month.getYear(), "month", month.getMonthValue()));
        assertThat(created.status()).isEqualTo(200);
        String run = created.body().get("id").asText();
        assertThat(call("POST", "/payroll/runs/" + run + "/calculate", admin, null).status()).isEqualTo(200);
        assertThat(call("POST", "/payroll/runs/" + run + "/submit", admin, null).status()).isEqualTo(200);
        // the preparer holds payroll.approve but separation of duties still refuses self-approval
        Res self = call("POST", "/payroll/runs/" + run + "/approve", admin, null);
        assertThat(self.status()).isEqualTo(403);
        assertThat(self.body().get("detail").asText()).contains("Separation of duties");
        // HR can prepare but not approve
        assertThat(call("POST", "/payroll/runs/" + run + "/approve", hr, null).status()).isEqualTo(403);
        assertThat(call("POST", "/payroll/runs/" + run + "/approve", principal, null).status()).isEqualTo(200);
        assertThat(call("POST", "/payroll/runs/" + run + "/lock", principal, null).status()).isEqualTo(200);
        assertThat(call("POST", "/payroll/runs/" + run + "/calculate", admin, null).status()).isEqualTo(409);
        assertThat(call("POST", "/payroll/runs", admin, java.util.Map.of("year", 2099, "month", 1)).status()).isEqualTo(400);
    }

    @Test
    void h_auditTrailRecordsSensitiveActions() throws Exception {
        Res audit = call("GET", "/audit?limit=200", admin, null);
        assertThat(audit.status()).isEqualTo(200);
        assertThat(audit.body().toString()).contains("payroll");
    }
}
