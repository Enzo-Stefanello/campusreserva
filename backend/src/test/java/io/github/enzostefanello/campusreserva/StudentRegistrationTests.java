package io.github.enzostefanello.campusreserva;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.enzostefanello.campusreserva.identidade.CadastroEstudanteRequest;
import io.github.enzostefanello.campusreserva.identidade.Perfil;
import io.github.enzostefanello.campusreserva.identidade.UsuarioRepository;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(CampusReservaApplicationTests.DatabaseConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class StudentRegistrationTests {

    private static final String PATH = "/api/auth/register";

    @LocalServerPort
    private int port;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private JsonMapper json;

    private HttpClient client;
    private Token token;
    private String email;
    private String password;
    private final List<String> secrets = new ArrayList<>();

    @BeforeEach
    void prepareAnonymousBrowser() throws Exception {
        client = browser();
        token = csrf(client);
        email = UUID.randomUUID() + "@example.test";
        password = UUID.randomUUID().toString();
        secrets.add(password);
    }

    @AfterEach
    void cleanUpAndCheckLogs(CapturedOutput output) {
        client.close();
        usuarios.findByEmail(email).ifPresent(usuario -> usuarios.deleteById(usuario.getId()));
        for (String secret : secrets) {
            assertThat(output.getAll().contains(secret)).as("Credentials must not appear in application logs").isFalse();
        }
    }

    @Test
    void registersStudentHashesUnchangedPasswordAndAllowsExplicitLoginOnly() throws Exception {
        password = "  " + UUID.randomUUID().toString().toUpperCase(Locale.ROOT) + "  ";
        secrets.add(password);
        var response = register(client, token, payload("  " + email.toUpperCase(Locale.ROOT) + "  ", password));
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).isEmpty();
        var usuario = usuarios.findByEmail(email).orElseThrow();
        String hash = usuario.getPasswordHash();
        secrets.add(hash);
        assertThat(usuario.getPerfil()).isEqualTo(Perfil.ESTUDANTE);
        assertThat(usuario.getEmail()).isEqualTo(email);
        assertThat(hash.equals(password)).isFalse();
        assertThat(hash.startsWith("{bcrypt}$2a$12$")).isTrue();
        assertThat(encoder.matches(password, hash)).isTrue();
        assertThat(encoder.matches(password.trim(), hash)).isFalse();
        assertThat(encoder.matches(password.toLowerCase(Locale.ROOT), hash)).isFalse();
        assertSafe(response);
        assertThat(get(client, PATH).statusCode()).isEqualTo(401); // Registration did not authenticate.

        var login = client.send(HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header(token.headerName(), token.token())
                .POST(HttpRequest.BodyPublishers.ofString("email=" + encode(email) + "&password=" + encode(password)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(204);
        assertSafe(login);
        assertThat(get(client, PATH).statusCode()).isEqualTo(405); // Authenticated; GET is not implemented.
    }

    @Test
    void equivalentEmailReturns409AndPreservesOriginalAccount() throws Exception {
        assertThat(register(client, token, payload(email, password)).statusCode()).isEqualTo(201);
        String originalHash = usuarios.findByEmail(email).orElseThrow().getPasswordHash();
        secrets.add(originalHash);
        String otherPassword = UUID.randomUUID().toString();
        secrets.add(otherPassword);
        var duplicate = register(client, token, payload(" " + email.toUpperCase(Locale.ROOT) + " ", otherPassword));
        assertProblem(duplicate, 409);
        assertThat(usuarios.findByEmail(email).orElseThrow().getPasswordHash().equals(originalHash)).isTrue();
    }

    @Test
    void concurrentEquivalentEmailsProduceExactlyOneStudent() throws Exception {
        long initialCount = usuarios.count();
        try (var otherClient = browser(); var executor = Executors.newFixedThreadPool(2)) {
            var otherToken = csrf(otherClient);
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            var first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                return register(client, token, payload(email, password));
            });
            var second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                return register(otherClient, otherToken, payload(" " + email.toUpperCase(Locale.ROOT) + " ", password));
            });
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var responses = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertThat(responses.stream().map(HttpResponse::statusCode)).containsExactlyInAnyOrder(201, 409);
            responses.forEach(this::assertSafe);
            assertProblem(responses.stream().filter(response -> response.statusCode() == 409).findFirst().orElseThrow(), 409);
        }
        assertThat(usuarios.count()).isEqualTo(initialCount + 1);
        assertThat(usuarios.findByEmail(email).orElseThrow().getPerfil()).isEqualTo(Perfil.ESTUDANTE);
    }

    @ParameterizedTest(name = "Invalid input: {0}")
    @ValueSource(strings = {"missingEmail", "nullEmail", "blankEmail", "invalidEmail", "longEmail",
            "missingPassword", "nullPassword", "blankPassword", "shortPassword", "longAsciiPassword",
            "longUtf8Password", "shortUnicodePassword"})
    void invalidInputReturns400WithoutPersistingOrExposingCredentials(String scenario) throws Exception {
        var body = payload(email, password);
        switch (scenario) {
            case "missingEmail" -> body.remove("email");
            case "nullEmail" -> body.put("email", null);
            case "blankEmail" -> body.put("email", "  ");
            case "invalidEmail" -> body.put("email", UUID.randomUUID().toString());
            case "longEmail" -> body.put("email", longEmail(255));
            case "missingPassword" -> body.remove("password");
            case "nullPassword" -> body.put("password", null);
            case "blankPassword" -> body.put("password", " ".repeat(8));
            case "shortPassword" -> body.put("password", password.substring(0, 7));
            case "longAsciiPassword" -> body.put("password", password.repeat(2) + "a");
            case "longUtf8Password" -> body.put("password", "é".repeat(19) + password);
            case "shortUnicodePassword" -> body.put("password", "😀".repeat(6) + password.charAt(0));
            default -> throw new IllegalArgumentException("Unknown test scenario");
        }
        if (body.get("password") instanceof String value && !value.isBlank()) secrets.add(value);
        long initialCount = usuarios.count();
        assertProblem(register(client, token, body), 400);
        assertThat(usuarios.count()).isEqualTo(initialCount);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMINISTRADOR", "PROFESSOR", "ESTUDANTE", "id", "passwordHash", "unexpected"})
    void unexpectedAttributesAreRejectedRatherThanIgnored(String attribute) throws Exception {
        var body = payload(email, password);
        if (List.of("ADMINISTRADOR", "PROFESSOR", "ESTUDANTE").contains(attribute)) {
            body.put("perfil", attribute);
        }
        else {
            body.put(attribute, UUID.randomUUID().toString());
        }
        assertProblem(register(client, token, body), 400);
        assertThat(usuarios.findByEmail(email)).isEmpty();
    }

    @Test
    void missingAndInvalidCsrfReturn403WithoutCreatingAccount() throws Exception {
        for (Token csrf : new Token[] {null, new Token(token.headerName(), UUID.randomUUID().toString())}) {
            var response = register(client, csrf, payload(email, password));
            assertThat(response.statusCode()).isEqualTo(403);
            assertSafe(response);
        }
        assertThat(usuarios.findByEmail(email)).isEmpty();
    }

    @Test
    void accepts254CharacterEmailAnd72BytePassword() throws Exception {
        email = longEmail(254);
        password = "é".repeat(18) + password;
        secrets.add(password);
        var response = register(client, token, payload(email, password));
        assertThat(response.statusCode()).isEqualTo(201);
        assertSafe(response);
        String hash = usuarios.findByEmail(email).orElseThrow().getPasswordHash();
        secrets.add(hash);
        assertThat(encoder.matches(password, hash)).isTrue();
    }

    @Test
    void acceptsMinimumEightCharacterPassword() throws Exception {
        password = password.substring(0, 8);
        secrets.add(password);
        assertThat(register(client, token, payload(email, password)).statusCode()).isEqualTo(201);
    }

    @Test
    void malformedJsonAndWrongContentTypeDoNotExposeCredentials() throws Exception {
        var malformed = client.send(HttpRequest.newBuilder(uri(PATH))
                .header("Content-Type", "application/json").header(token.headerName(), token.token())
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload(email, password)) + "?"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertProblem(malformed, 400);
        var wrongType = client.send(HttpRequest.newBuilder(uri(PATH))
                .header("Content-Type", "text/plain").header(token.headerName(), token.token())
                .POST(HttpRequest.BodyPublishers.ofString(password)).build(), HttpResponse.BodyHandlers.ofString());
        assertProblem(wrongType, 415);
        assertThat(usuarios.findByEmail(email)).isEmpty();
    }

    @Test
    void requestCannotExposePasswordThroughToStringOrSerialization() {
        var request = new CadastroEstudanteRequest(email, password);
        assertThat(request.toString().contains(password)).isFalse();
        assertThat(json.writeValueAsString(request).contains(password)).isFalse();
    }

    private String longEmail(int length) {
        String localPart = UUID.randomUUID().toString().replace("-", "").repeat(2);
        return localPart + "@" + "a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(length - 193);
    }

    private Map<String, Object> payload(String emailValue, String passwordValue) {
        var body = new HashMap<String, Object>();
        body.put("email", emailValue);
        body.put("password", passwordValue);
        return body;
    }

    private HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private Token csrf(HttpClient browser) throws Exception {
        var response = get(browser, "/api/auth/csrf");
        assertThat(response.statusCode()).isEqualTo(200);
        return new Token(JsonPath.read(response.body(), "$.headerName"), JsonPath.read(response.body(), "$.token"));
    }

    private HttpResponse<String> register(HttpClient browser, Token csrf, Map<String, Object> body) throws Exception {
        var request = HttpRequest.newBuilder(uri(PATH)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (csrf != null) request.header(csrf.headerName(), csrf.token());
        var response = browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertSafe(response);
        return response;
    }

    private HttpResponse<String> get(HttpClient browser, String path) throws Exception {
        return browser.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/problem+json");
        var problem = json.readTree(response.body());
        assertThat(problem.path("status").asInt()).isEqualTo(status);
        assertThat(problem.path("title").asString()).isNotBlank();
        assertThat(problem.path("detail").asString()).isNotBlank();
        assertThat(problem.path("instance").asString()).isEqualTo(PATH);
        if (problem.has("type")) assertThat(problem.path("type").asString()).isEqualTo("about:blank");
        assertSafe(response);
    }

    private void assertSafe(HttpResponse<String> response) {
        for (String secret : secrets) {
            assertThat(response.body().contains(secret) || response.headers().toString().contains(secret))
                    .as("Response must not expose credentials").isFalse();
        }
        assertThat(response.body()).doesNotContain("{bcrypt}", "passwordHash", "password_hash", "uk_users_email", "INSERT INTO");
    }

    private record Token(String headerName, String token) {
    }
}
