package az.ingress.core.configuration;

import az.ingress.core.prompt.PromptTemplates;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfiguration {

    /**
     * Provider-neutral chat client; the model is configured only through {@code spring.ai.*} properties.
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder, PromptTemplates prompts) {
        return builder.defaultSystem(prompts.systemPrompt()).build();
    }
}
