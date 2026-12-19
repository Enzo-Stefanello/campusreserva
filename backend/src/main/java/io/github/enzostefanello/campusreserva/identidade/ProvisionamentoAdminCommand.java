package io.github.enzostefanello.campusreserva.identidade;

import java.io.Console;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.function.BiConsumer;

public final class ProvisionamentoAdminCommand {

    private ProvisionamentoAdminCommand() {
    }

    public static int run(Console console, PrintStream output, BiConsumer<String, char[]> provisionar) {
        if (console == null || !console.isTerminal()) {
            output.println("Provisionamento requer um console interativo.");
            return 1;
        }

        char[] password = null;
        char[] confirmation = null;
        try {
            String email = console.readLine("E-mail do primeiro administrador: ");
            password = console.readPassword("Senha: ");
            confirmation = console.readPassword("Confirme a senha: ");
            if (email == null || password == null || confirmation == null || !Arrays.equals(password, confirmation)) {
                output.println("Entrada cancelada ou confirmação inválida. Nenhuma conta criada.");
                return 1;
            }
            Arrays.fill(confirmation, '\0');
            provisionar.accept(email, password);
            output.println("Primeiro administrador provisionado.");
            return 0;
        }
        catch (ProvisionamentoAdminService.Recusa exception) {
            output.println(exception.getMessage());
            return 1;
        }
        catch (RuntimeException exception) {
            output.println("O provisionamento não pôde ser confirmado.");
            return 1;
        }
        finally {
            if (password != null) Arrays.fill(password, '\0');
            if (confirmation != null) Arrays.fill(confirmation, '\0');
        }
    }
}
