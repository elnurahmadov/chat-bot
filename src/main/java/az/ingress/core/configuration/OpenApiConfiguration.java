package az.ingress.core.configuration;

import az.ingress.core.security.HeaderIdentityResolver;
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
                .description("AI assistant for bank customers (RAG over the bank's public documents) with handoff to operators.")
                .version("v1"));
    }

    /**
     * Shows the temporary identity header of each area in Swagger UI: admin, operator or customer.
     */
    @Bean
    OpenApiCustomizer identityHeaderCustomizer() {
        return openApi -> openApi.getPaths().forEach((path, item) -> {
            if (!path.startsWith("/api/")) {
                return;
            }
            String header;
            String example;
            if (path.startsWith("/api/v1/admin/")) {
                header = HeaderIdentityResolver.ADMIN_HEADER;
                example = "admin.user";
            } else if (path.startsWith("/api/v1/operator/")) {
                header = HeaderIdentityResolver.OPERATOR_HEADER;
                example = "operator.user";
            } else {
                header = HeaderIdentityResolver.CUSTOMER_HEADER;
                example = "customer-1";
            }
            item.readOperations().forEach(operation -> operation.addParametersItem(new HeaderParameter()
                .name(header)
                .description("TEMPORARY: caller identity until authentication is integrated")
                .required(true)
                .schema(new StringSchema().example(example))));
        });
    }
}
