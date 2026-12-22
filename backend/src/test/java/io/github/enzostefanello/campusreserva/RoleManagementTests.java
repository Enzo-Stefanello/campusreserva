package io.github.enzostefanello.campusreserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.enzostefanello.campusreserva.identidade.Perfil;
import io.github.enzostefanello.campusreserva.identidade.Usuario;
import io.github.enzostefanello.campusreserva.identidade.UsuarioRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CampusReservaApplicationTests.DatabaseConfiguration.class)
class RoleManagementTests {

    private static final String PATH = "/api/admin/users/{id}/role";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PasswordEncoder encoder;

    private final List<Long> fixtureIds = new ArrayList<>();
    private String password;
    private String hash;

    @BeforeEach
    void prepareCredentials() {
        password = UUID.randomUUID().toString();
        hash = encoder.encode(password);
    }

    @AfterEach
    void deleteFixtures() {
        usuarios.deleteAllById(fixtureIds);
    }

    @Test
    void adminPromotesStudentToProfessorAndCanChangeTheRoleAgain() throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        var student = create(Perfil.ESTUDANTE);
        change(admin, student, Perfil.PROFESSOR).andExpect(status().isNoContent());
        assertThat(roleInDatabase(student)).isEqualTo(Perfil.PROFESSOR);
        change(admin, student, Perfil.ESTUDANTE).andExpect(status().isNoContent());
        var stored = usuarios.findById(student.getId()).orElseThrow();
        assertThat(stored.getPerfil()).isEqualTo(Perfil.ESTUDANTE);
        assertThat(stored.getEmail()).isEqualTo(student.getEmail());
        assertThat(stored.getPasswordHash().equals(hash)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"ESTUDANTE", "PROFESSOR"})
    void nonAdminCannotChangeAnotherUsersRole(Perfil role) throws Exception {
        var actor = login(create(role));
        var target = create(Perfil.ESTUDANTE);
        change(actor, target, Perfil.ADMINISTRADOR).andExpect(status().isForbidden());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void anonymousRequestWithValidCsrfReturns401() throws Exception {
        var target = create(Perfil.ESTUDANTE);
        mvc.perform(request(target.getId(), body(Perfil.PROFESSOR)).with(csrf()))
                .andExpect(status().isUnauthorized());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void missingAndInvalidCsrfReturn403EvenForAdmin() throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        var target = create(Perfil.ESTUDANTE);
        mvc.perform(request(target.getId(), body(Perfil.PROFESSOR)).session(admin))
                .andExpect(status().isForbidden());
        mvc.perform(request(target.getId(), body(Perfil.PROFESSOR)).session(admin).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void adminCannotDemoteSelfEvenWhenAnotherAdminExists() throws Exception {
        var actor = create(Perfil.ADMINISTRADOR);
        var session = login(actor);
        create(Perfil.ADMINISTRADOR);
        change(session, actor, Perfil.PROFESSOR).andExpect(status().isForbidden());
        assertThat(roleInDatabase(actor)).isEqualTo(Perfil.ADMINISTRADOR);
    }

    @Test
    void adminRevokedInDatabaseCannotUseAnExistingSessionToChangeRoles() throws Exception {
        var revoked = create(Perfil.ADMINISTRADOR);
        var oldSession = login(revoked);
        var target = create(Perfil.ESTUDANTE);
        var actingAdmin = login(create(Perfil.ADMINISTRADOR));
        change(actingAdmin, revoked, Perfil.PROFESSOR).andExpect(status().isNoContent());
        assertThat(roleInDatabase(revoked)).isEqualTo(Perfil.PROFESSOR);

        change(oldSession, target, Perfil.PROFESSOR).andExpect(status().isForbidden());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void concurrentMutualDemotionsLeaveExactlyOneAdmin() throws Exception {
        var first = create(Perfil.ADMINISTRADOR);
        var second = create(Perfil.ADMINISTRADOR);
        var firstSession = login(first);
        var secondSession = login(second);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> demote(ready, start, firstSession, second));
            var secondResult = executor.submit(() -> demote(ready, start, secondSession, first));
            boolean bothReady = ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            assertThat(bothReady).isTrue();
            assertThat(List.of(firstResult.get(30, TimeUnit.SECONDS), secondResult.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 403);
        }
        assertThat(List.of(roleInDatabase(first), roleInDatabase(second)))
                .containsExactlyInAnyOrder(Perfil.ADMINISTRADOR, Perfil.PROFESSOR);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"perfil\":\"INVALIDO\"}", "{\"perfil\":null}", "{}", "{", ""})
    void invalidProfileOrBodyReturns400ProblemDetail(String payload) throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        var target = create(Perfil.ESTUDANTE);
        expectProblem(mvc.perform(request(target.getId(), payload).session(admin).with(csrf())), 400);
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void unknownUserReturns404ProblemDetail() throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        expectProblem(mvc.perform(request(Long.MAX_VALUE, body(Perfil.PROFESSOR)).session(admin).with(csrf())), 404);
    }

    @Test
    void nonNumericIdAndUnsupportedContentTypeAreRejected() throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        var target = create(Perfil.ESTUDANTE);
        expectProblem(mvc.perform(request("invalid-id", body(Perfil.PROFESSOR)).session(admin).with(csrf())), 400);
        expectProblem(mvc.perform(request(target.getId(), body(Perfil.PROFESSOR))
                .contentType(MediaType.TEXT_PLAIN).session(admin).with(csrf())), 415);
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
    }

    @Test
    void promotionRequiresFreshLoginBeforeNewAuthorityIsUsable() throws Exception {
        var admin = login(create(Perfil.ADMINISTRADOR));
        var promoted = create(Perfil.ESTUDANTE);
        var oldSession = login(promoted);
        var target = create(Perfil.ESTUDANTE);
        change(admin, promoted, Perfil.ADMINISTRADOR).andExpect(status().isNoContent());
        assertThat(roleInDatabase(promoted)).isEqualTo(Perfil.ADMINISTRADOR);
        change(oldSession, target, Perfil.PROFESSOR).andExpect(status().isForbidden());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.ESTUDANTE);
        change(login(promoted), target, Perfil.PROFESSOR).andExpect(status().isNoContent());
        assertThat(roleInDatabase(target)).isEqualTo(Perfil.PROFESSOR);
    }

    private int demote(CountDownLatch ready, CountDownLatch start, MockHttpSession session, Usuario target)
            throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for the concurrent request");
        }
        return change(session, target, Perfil.PROFESSOR).andReturn().getResponse().getStatus();
    }

    private Usuario create(Perfil role) {
        var user = usuarios.saveAndFlush(new Usuario(UUID.randomUUID() + "@example.test", hash, role));
        fixtureIds.add(user.getId());
        return user;
    }

    private MockHttpSession login(Usuario user) throws Exception {
        var request = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", user.getEmail()).param("password", password).with(csrf()))
                .andExpect(status().isNoContent()).andReturn().getRequest();
        var session = (MockHttpSession) request.getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private ResultActions change(MockHttpSession session, Usuario target, Perfil role) throws Exception {
        return mvc.perform(request(target.getId(), body(role)).session(session).with(csrf()));
    }

    private MockHttpServletRequestBuilder request(Object id, String payload) {
        return patch(PATH, id).contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private String body(Perfil role) {
        return "{\"perfil\":\"" + role.name() + "\"}";
    }

    private Perfil roleInDatabase(Usuario user) {
        return Perfil.valueOf(jdbc.queryForObject("SELECT perfil FROM users WHERE id = ?", String.class, user.getId()));
    }

    private void expectProblem(ResultActions result, int statusCode) throws Exception {
        result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }
}
