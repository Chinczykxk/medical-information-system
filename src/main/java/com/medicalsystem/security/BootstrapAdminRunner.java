
package com.medicalsystem.security;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "app.bootstrap-admin.enabled",
        havingValue = "true"
)
public class BootstrapAdminRunner implements ApplicationRunner {

    private final BootstrapAdminService bootstrapAdminService;
    private final Environment environment;

    public BootstrapAdminRunner(
            BootstrapAdminService bootstrapAdminService,
            Environment environment
    ) {
        this.bootstrapAdminService = bootstrapAdminService;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {

        String username = environment.getRequiredProperty(
                "BOOTSTRAP_ADMIN_USERNAME"
        );

        String password = environment.getRequiredProperty(
                "BOOTSTRAP_ADMIN_PASSWORD"
        );

        Long hospitalId = Long.valueOf(
                environment.getRequiredProperty(
                        "BOOTSTRAP_ADMIN_HOSPITAL_ID"
                )
        );

        bootstrapAdminService.createInitialAdmin(
                hospitalId,
                username,
                password
        );

        System.out.println(
                "Pierwszy administrator został utworzony"
        );
    }
}
