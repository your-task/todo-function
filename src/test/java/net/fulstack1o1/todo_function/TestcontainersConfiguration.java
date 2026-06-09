package net.fulstack1o1.todo_function;

import io.awspring.cloud.dynamodb.DynamoDbTableNameResolver;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    static final GenericContainer<?> localStack;

    static {
        localStack = new GenericContainer<>(DockerImageName.parse("localstack/localstack:3"))
                .withExposedPorts(4566)
                .withEnv("SERVICES", "dynamodb")
                .withEnv("AWS_ACCESS_KEY_ID", "test")
                .withEnv("AWS_SECRET_ACCESS_KEY", "test")
                .withEnv("AWS_DEFAULT_REGION", "eu-central-1");
        localStack.start();
    }

    @Bean
    GenericContainer<?> localStack() {
        return localStack;
    }

    @Bean
    DynamicPropertyRegistrar localStackProperties() {
        return registry -> {
            registry.add("spring.cloud.aws.dynamodb.endpoint",
                    () -> "http://%s:%d".formatted(localStack.getHost(), localStack.getMappedPort(4566)));
            registry.add("spring.cloud.aws.credentials.access-key", () -> "test");
            registry.add("spring.cloud.aws.credentials.secret-key", () -> "test");
            registry.add("spring.cloud.aws.region.static", () -> "eu-central-1");
        };
    }

    // Creates the table in the local/test context. @ConditionalOnProperty cannot use
    // DynamicPropertyRegistrar values (timing: condition evaluation precedes bean registration),
    // so table creation is handled here directly instead of relying on the main-app bean.
    @Bean
    ApplicationRunner localCreateTodoTable(DynamoDbClient dynamoDbClient, DynamoDbTableNameResolver tableNameResolver) {
        return args -> {
            try {
                dynamoDbClient.createTable(r -> r
                        .tableName(tableNameResolver.resolve(Todo.class))
                        .attributeDefinitions(a -> a.attributeName("id").attributeType(ScalarAttributeType.S))
                        .keySchema(k -> k.attributeName("id").keyType(KeyType.HASH))
                        .billingMode(BillingMode.PAY_PER_REQUEST));
            } catch (ResourceInUseException ignored) {}
        };
    }
}
