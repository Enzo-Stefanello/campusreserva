package io.github.enzostefanello.campusreserva;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.enzostefanello.campusreserva.identidade.Perfil;
import io.github.enzostefanello.campusreserva.identidade.ProvisionamentoAdminService;
import io.github.enzostefanello.campusreserva.identidade.Usuario;
import io.github.enzostefanello.campusreserva.identidade.UsuarioRepository;
import jakarta.servlet.http.HttpSession;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({CampusReservaApplicationTests.DatabaseConfiguration.class,
        SessionAuthenticationTests.ProtectedController.class})
class SessionAuthenticationTests {

    @LocalServerPort
    private int port;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private ProvisionamentoAdminService provisionamento;

    private HttpClient client;
    private CookieManager cookies;
    private Usuario usuario;
    private String password;

    @BeforeEach
    void prepareIsolatedUserAndBrowser() {
        cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        client = HttpClient.newBuilder().cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        password = UUID.randomUUID().toString();
        usuario = usuarios.saveAndFlush(new Usuario(UUID.randomUUID() + "@example.test",
                encoder.encode(password), Perfil.ESTUDANTE));
    }

    @AfterEach
    void cleanUp() {
        client.close();
        usuarios.deleteById(usuario.getId());
    }

    @Test
    void provisionedAdministratorCanLogInThroughExistingFlow() throws Exception {
        String adminEmail = "admin-" + usuario.getEmail();
        String adminPassword = UUID.randomUUID().toString();
        char[] buffer = adminPassword.toCharArray();
        try {
            provisionamento.provisionar(adminEmail, buffer);
            assertThat(login(adminEmail, adminPassword, csrf()).statusCode()).isEqualTo(204);
            var response = get("/test/session");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(adminEmail + "|ROLE_ADMINISTRADOR|1800");
        }
        finally {
            Arrays.fill(buffer, '\0');
            usuarios.findByEmail(adminEmail).ifPresent(admin -> usuarios.deleteById(admin.getId()));
        }
    }

    @Test
    void publicHealthAndCsrfDoNotExposePrivateData() throws Exception {
        var health = get("/actuator/health");
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(health.body()).isEqualTo("{\"status\":\"UP\"}");
        var response = get("/api/auth/csrf");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        assertThat(csrfFrom(response).token()).isNotBlank();
        assertThat(csrfFrom(response).headerName()).isEqualTo("X-CSRF-TOKEN");
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie).contains("HttpOnly", "SameSite=Lax");
        assertThat(cookie).doesNotContain("Secure"); // Local HTTP remains usable.
        assertThat(get("/test/session").statusCode()).isEqualTo(401);
        assertThat(get("/actuator/env").statusCode()).isEqualTo(401);
        assertThat(get("/api/auth/login").statusCode()).isEqualTo(401);
    }

    @Test
    void loginNormalizesEmailPersistsContextAndPreventsSessionFixation() throws Exception {
        var token = csrf();
        String originalSession = sessionId();
        var login = login("  " + usuario.getEmail().toUpperCase(Locale.ROOT) + "  ", password, token);
        assertThat(login.statusCode()).isEqualTo(204);
        assertThat(login.headers().firstValue("Location")).isEmpty();
        assertThat(sessionId()).isNotEqualTo(originalSession);
        var protectedResponse = get("/test/session");
        assertThat(protectedResponse.statusCode()).isEqualTo(200);
        assertThat(protectedResponse.body()).isEqualTo(usuario.getEmail() + "|ROLE_ESTUDANTE|1800");
        assertThat(getWithSessionId(originalSession).statusCode()).isEqualTo(401);
    }

    @Test
    void invalidCredentialsAndUnknownUserReturn401WithoutRedirect() throws Exception {
        var token = csrf();
        for (String email : new String[] {usuario.getEmail(), UUID.randomUUID() + "@example.test"}) {
            var response = login(email, UUID.randomUUID().toString(), token);
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.headers().firstValue("Location")).isEmpty();
            assertThat(response.body()).isEmpty();
            assertThat(get("/test/session").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void loginRequiresValidCsrfAndRejectsJsonCredentials() throws Exception {
        assertThat(login(usuario.getEmail(), password, null).statusCode()).isEqualTo(403);
        var token = csrf();
        assertThat(login(usuario.getEmail(), password,
                new Token(token.headerName(), UUID.randomUUID().toString())).statusCode()).isEqualTo(403);
        var json = HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header(token.headerName(), token.token())
                .POST(HttpRequest.BodyPublishers.ofString("{}"));
        assertThat(send(json).statusCode()).isEqualTo(401);
        assertThat(get("/test/session").statusCode()).isEqualTo(401);
    }

    @Test
    void csrfIsRenewedAfterLoginAndLogoutAndOldSessionCannotBeReused() throws Exception {
        var beforeLogin = csrf();
        assertThat(login(usuario.getEmail(), password, beforeLogin).statusCode()).isEqualTo(204);
        assertThat(post("/test/session", "", beforeLogin).statusCode()).isEqualTo(403);
        var authenticatedToken = csrf();
        assertThat(post("/test/session", "", authenticatedToken).statusCode()).isEqualTo(204);
        String authenticatedSession = sessionId();
        var logout = post("/api/auth/logout", "", authenticatedToken);
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.headers().firstValue("Location")).isEmpty();
        assertThat(logout.headers().allValues("Set-Cookie").stream()
                .flatMap(value -> HttpCookie.parse(value).stream()))
                .anyMatch(cookie -> cookie.getName().equals("JSESSIONID")
                        && cookie.getValue().isEmpty() && cookie.hasExpired());
        assertThat(getWithSessionId(authenticatedSession).statusCode()).isEqualTo(401);
        assertThat(get("/test/session").statusCode()).isEqualTo(401);
        var afterLogout = csrf();
        assertThat(login(usuario.getEmail(), password, authenticatedToken).statusCode()).isEqualTo(403);
        assertThat(login(usuario.getEmail(), password, afterLogout).statusCode()).isEqualTo(204);
    }

    @Test
    void logoutAndStateChangesRequireCsrfAndGetDoesNotLogOut() throws Exception {
        assertThat(login(usuario.getEmail(), password, csrf()).statusCode()).isEqualTo(204);
        assertThat(post("/test/session", "", null).statusCode()).isEqualTo(403);
        assertThat(post("/api/auth/logout", "", null).statusCode()).isEqualTo(403);
        assertThat(get("/api/auth/logout").statusCode()).isEqualTo(404);
        assertThat(get("/test/session").statusCode()).isEqualTo(200);
    }

    @Test
    void authenticatedAccessDeniedReturns403() throws Exception {
        assertThat(login(usuario.getEmail(), password, csrf()).statusCode()).isEqualTo(204);
        assertThat(get("/test/denied").statusCode()).isEqualTo(403);
    }

    @Test
    void expiredSessionRequiresAuthenticationAgain() throws Exception {
        assertThat(login(usuario.getEmail(), password, csrf()).statusCode()).isEqualTo(204);
        assertThat(post("/test/expire", "", csrf()).statusCode()).isEqualTo(204);
        Thread.sleep(1500); // Only the test session uses a one-second inactivity timeout.
        assertThat(get("/test/session").statusCode()).isEqualTo(401);
    }

    @Test
    void oversizedUtf8PasswordIsRejectedByNativeLogin() throws Exception {
        String boundaryPassword = "é".repeat(18) + UUID.randomUUID(); // 72 UTF-8 bytes.
        usuarios.deleteById(usuario.getId());
        usuario = usuarios.saveAndFlush(new Usuario(usuario.getEmail(), encoder.encode(boundaryPassword), Perfil.ESTUDANTE));
        var token = csrf();
        assertThat(login(usuario.getEmail(), boundaryPassword + "a", token).statusCode()).isEqualTo(401);
        assertThat(login(usuario.getEmail(), boundaryPassword, token).statusCode()).isEqualTo(204);
    }

    private Token csrf() throws Exception {
        var response = get("/api/auth/csrf");
        assertThat(response.statusCode()).isEqualTo(200);
        return csrfFrom(response);
    }

    private Token csrfFrom(HttpResponse<String> response) {
        return new Token(JsonPath.read(response.body(), "$.headerName"), JsonPath.read(response.body(), "$.token"));
    }

    private HttpResponse<String> login(String email, String rawPassword, Token token) throws Exception {
        return post("/api/auth/login", "email=" + encode(email) + "&password=" + encode(rawPassword), token);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private HttpResponse<String> post(String path, String body, Token token) throws Exception {
        var request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header(token.headerName(), token.token());
        }
        return send(request);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).GET());
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String sessionId() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("JSESSIONID"))
                .findFirst().orElseThrow().getValue();
    }

    private HttpResponse<String> getWithSessionId(String id) throws Exception {
        try (var otherClient = HttpClient.newHttpClient()) {
            return otherClient.send(HttpRequest.newBuilder(uri("/test/session"))
                    .header("Cookie", "JSESSIONID=" + id).GET().build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private record Token(String headerName, String token) {
    }

    @RestController
    static class ProtectedController {
        @GetMapping("/test/session")
        String session(Authentication authentication, HttpSession session) {
            return authentication.getName() + "|" + authentication.getAuthorities().iterator().next()
                    + "|" + session.getMaxInactiveInterval();
        }

        @PostMapping("/test/session")
        org.springframework.http.ResponseEntity<Void> change() {
            return org.springframework.http.ResponseEntity.noContent().build();
        }

        @PostMapping("/test/expire")
        org.springframework.http.ResponseEntity<Void> expire(HttpSession session) {
            session.setMaxInactiveInterval(1);
            return org.springframework.http.ResponseEntity.noContent().build();
        }

        @GetMapping("/test/denied")
        void denied() {
            throw new AccessDeniedException("Test-only denied operation");
        }
    }
}
