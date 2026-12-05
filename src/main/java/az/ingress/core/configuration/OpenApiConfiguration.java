package az.ingress.core.configuration;

import az.ingress.core.security.HeaderEmployeeContextResolver;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI chatbotOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Bank Assistant Chatbot API")
                        .description("Internal AI assistant for bank employees (RAG over internal documents).")
                        .version("v1"));
    }

    /** Shows the temporary employee header on every business endpoint in Swagger UI. */
    @Bean
    OpenApiCustomizer employeeHeaderCustomizer() {
        return openApi -> openApi.getPaths().forEach((path, item) -> {
            if (path.startsWith("/api/")) {
                item.readOperations().forEach(operation -> operation.addParametersItem(new HeaderParameter()
                        .name(HeaderEmployeeContextResolver.HEADER)
                        .description("TEMPORARY: employee username until authentication is integrated")
                        .required(true)
                        .schema(new StringSchema().example("test.user"))));
            }
        });
    }
}
