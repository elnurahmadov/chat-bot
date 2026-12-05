package az.ingress;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base class for integration tests: one shared pgvector container, Liquibase runs against it.
 * Models are never called: {@link ChatModel} is a Mockito mock, embeddings come from {@link FakeEmbeddingModel}.
 * <p>
 * Singleton container: started once for the whole test run (stopped by Testcontainers' Ryuk at JVM exit).
 * Do not use {@code @Testcontainers/@Container} here — they stop the container after each test class while Spring
 * keeps the cached context pointing at it.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(AbstractIntegrationTest.TestModelsConfiguration.class)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:pg17")
            .withCopyFileToContainer(
                    MountableFile.forHostPath("docker/postgres/init/01-create-schema.sql"),
                    "/docker-entrypoint-initdb.d/01-create-schema.sql");

    static {
        POSTGRES.start();
    }

    @MockitoBean
    protected ChatModel chatModel;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestModelsConfiguration {

        @Bean
        @Primary
        EmbeddingModel fakeEmbeddingModel() {
            return new FakeEmbeddingModel();
        }
    }
}
