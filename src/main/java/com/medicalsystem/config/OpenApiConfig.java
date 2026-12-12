
package com.medicalsystem.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI medicalSystemOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Medical Information System API")
                        .version("1.0.0")
                        .description(
                                "API systemu zarządzania informacją "
                                        + "medyczną w wielu szpitalach."
                        ));
    }
}
