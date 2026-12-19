package io.github.enzostefanello.campusreserva;

import io.github.enzostefanello.campusreserva.identidade.ProvisionamentoAdminCommand;
import io.github.enzostefanello.campusreserva.identidade.ProvisionamentoAdminService;
import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CampusReservaApplication {

    public static void main(String[] args) {
        if (Arrays.asList(args).contains("--provision-first-admin")) {
            if (args.length != 1) {
                System.err.println("O provisionamento não aceita argumentos adicionais.");
                System.exit(1);
                return;
            }
            int result = ProvisionamentoAdminCommand.run(System.console(), System.err, (email, password) -> {
                try (var context = startProvisioningContext()) {
                    context.getBean(ProvisionamentoAdminService.class).provisionar(email, password);
                }
            });
            System.exit(result);
            return;
        }
        SpringApplication.run(CampusReservaApplication.class, args);
    }

    private static org.springframework.context.ConfigurableApplicationContext startProvisioningContext() {
        var application = new SpringApplication(CampusReservaApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        return application.run("--spring.main.web-application-type=none",
                "--spring.main.banner-mode=off", "--logging.level.root=OFF",
                "--logging.level.org.hibernate.orm.jdbc.bind=OFF", "--spring.jpa.show-sql=false");
    }
}
