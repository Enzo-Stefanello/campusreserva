package io.github.enzostefanello.campusreserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.enzostefanello.campusreserva.identidade.Perfil;
import io.github.enzostefanello.campusreserva.identidade.ProvisionamentoAdminCommand;
import io.github.enzostefanello.campusreserva.identidade.ProvisionamentoAdminService;
import io.github.enzostefanello.campusreserva.identidade.Usuario;
import io.github.enzostefanello.campusreserva.identidade.UsuarioRepository;
import java.io.ByteArrayOutputStream;
import java.io.Console;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import(CampusReservaApplicationTests.DatabaseConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class FirstAdminProvisioningTests {

    @Autowired
    private ProvisionamentoAdminService service;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;

    private final String email = UUID.randomUUID() + "@example.test";
    private final String password = "  " + UUID.randomUUID() + "  ";

    @AfterEach
    void cleanTemporaryDatabase() {
        usuarios.deleteAll();
    }

    @Test
    void createsFirstAdminInEmptyDatabaseWithoutLeakingCredentials(CapturedOutput captured) {
        assertThat(usuarios.count()).isZero();
        char[] entered = password.toCharArray();
        char[] confirmation = password.toCharArray();
        var output = new ByteArrayOutputStream();
        int result = run(" " + email.toUpperCase(Locale.ROOT) + " ", entered, confirmation, output);
        assertThat(result).isZero();
        var admin = usuarios.findByEmail(email).orElseThrow();
        assertThat(admin.getPerfil()).isEqualTo(Perfil.ADMINISTRADOR);
        assertThat(encoder.matches(password, admin.getPasswordHash())).isTrue();
        assertThat(entered).containsOnly('\0');
        assertThat(confirmation).containsOnly('\0');
        assertThat((output.toString() + captured.getAll()).contains(password)).isFalse();
        assertThat((output.toString() + captured.getAll()).contains(admin.getPasswordHash())).isFalse();
    }

    @Test
    void createsAdminAlongsideStudentsAndRejectsRepeatedRuns() {
        var student = saveStudent();
        String adminEmail = "admin-" + email;
        assertThat(run(adminEmail)).isZero();
        assertThat(run("second-" + email)).isNotZero();
        assertThat(usuarios.findByEmail(email).orElseThrow().getPerfil()).isEqualTo(Perfil.ESTUDANTE);
        assertThat(usuarios.findByEmail(adminEmail).orElseThrow().getPerfil()).isEqualTo(Perfil.ADMINISTRADOR);
        assertThat(usuarios.count()).isEqualTo(2);
        assertThat(usuarios.findByEmail(email).orElseThrow().getId()).isEqualTo(student.getId());
    }

    @Test
    void refusesExistingStudentEmailWithoutChangingAccount() {
        var original = saveStudent();
        assertThat(run(" " + email.toUpperCase(Locale.ROOT) + " ")).isNotZero();
        var unchanged = usuarios.findById(original.getId()).orElseThrow();
        assertThat(unchanged.getPerfil()).isEqualTo(Perfil.ESTUDANTE);
        assertThat(unchanged.getPasswordHash().equals(original.getPasswordHash())).isTrue();
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void concurrentProvisioningWithDifferentEmailsCreatesOnlyOneAdmin() throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> concurrentRun(email, ready, start));
            var second = workers.submit(() -> concurrentRun("second-" + email, ready, start));
            boolean bothReady = ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            assertThat(bothReady).isTrue();
            assertThat(new int[] {first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(0, 1);
        }
        assertThat(usuarios.findAll()).extracting(Usuario::getPerfil).containsExactly(Perfil.ADMINISTRADOR);
    }

    @Test
    void rejectsMissingOrNonInteractiveConsoleAndMismatchedConfirmation() {
        var output = new ByteArrayOutputStream();
        try (var stream = new PrintStream(output)) {
            assertThat(ProvisionamentoAdminCommand.run(null, stream, service::provisionar)).isNotZero();
            assertThat(ProvisionamentoAdminCommand.run(mock(Console.class), stream, service::provisionar)).isNotZero();
        }
        char[] entered = password.toCharArray();
        char[] mismatch = UUID.randomUUID().toString().toCharArray();
        assertThat(run(email, entered, mismatch, output)).isNotZero();
        assertThat(entered).containsOnly('\0');
        assertThat(mismatch).containsOnly('\0');
        assertThat(usuarios.count()).isZero();
        assertThat(output.toString().contains(password)).isFalse();
    }

    @Test
    void rejectsInvalidEmailAndPasswordsWithoutWriting() {
        assertThat(run("invalid-email")).isNotZero();
        for (String invalid : new String[] {"😀".repeat(7), "é".repeat(37), " ".repeat(8)}) {
            assertThat(run(email, invalid.toCharArray(), invalid.toCharArray(), new ByteArrayOutputStream())).isNotZero();
        }
        assertThat(usuarios.count()).isZero();
    }

    private int concurrentRun(String address, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for concurrent run");
        }
        return run(address);
    }

    private int run(String address) {
        return run(address, password.toCharArray(), password.toCharArray(), new ByteArrayOutputStream());
    }

    private int run(String address, char[] entered, char[] confirmation, ByteArrayOutputStream output) {
        var console = mock(Console.class);
        when(console.isTerminal()).thenReturn(true);
        when(console.readLine(anyString())).thenReturn(address);
        when(console.readPassword(anyString())).thenReturn(entered, confirmation);
        try (var stream = new PrintStream(output)) {
            return ProvisionamentoAdminCommand.run(console, stream, service::provisionar);
        }
    }

    private Usuario saveStudent() {
        char[] secret = UUID.randomUUID().toString().toCharArray();
        try {
            return usuarios.saveAndFlush(new Usuario(email, encoder.encode(java.nio.CharBuffer.wrap(secret)), Perfil.ESTUDANTE));
        }
        finally {
            Arrays.fill(secret, '\0');
        }
    }
}
