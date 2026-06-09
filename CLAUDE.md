# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Stack Versions

| Component | Version |
|---|---|
| Java | 25 |
| Spring Boot | 4.0.6 |
| Spring Cloud AWS | 4.0.2 |
| AWS Serverless Java Container (Spring Boot 4) | 3.0.1 |
| Testcontainers | managed by Spring Boot BOM |

## Commands

```bash
# Build
./mvnw clean package

# Run all tests
./mvnw test

# Run a single test class
./mvnw test -Dtest=TodoFunctionApplicationTests

# Run a single test method
./mvnw test -Dtest=TodoFunctionApplicationTests#createTodo_returnsCreatedWithSuppliedFields

# Run locally with auto-started LocalStack (no docker-compose needed)
./mvnw spring-boot:test-run
# or run TestTodoFunctionApplication directly from the IDE
```

For local development with docker-compose instead:
```bash
docker compose up -d
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

## Architecture

**Runtime target**: AWS Lambda via `aws-serverless-java-container-springboot4`. The app is a standard Spring MVC app (Tomcat embedded, `RouterFunctions` routing) that the Lambda adapter wraps — no special Lambda handler code needed.

**DynamoDB access**: Spring Cloud AWS 4.0.2 (`DynamoDbTemplate`). All entity mapping goes through the AWS Enhanced Client (`@DynamoDbBean`, `@DynamoDbPartitionKey`). The `DynamoDbTemplate` is auto-configured by `spring-cloud-aws-starter-dynamodb`.

**Routing**: All routes live in a single `RouterFunction` bean using `RouterFunctions.route().path(...)` builder style. Declare literal routes (e.g. `GET /todo/tags`) before path-variable routes (e.g. `GET /todo/{id}`) — the builder matches in declaration order and literals must win over variables.

**Content-Type gotcha**: `ServerResponse` from functional routing does **not** infer `application/json` automatically unlike `@RestController`. Every response with a body requires explicit `.contentType(APPLICATION_JSON)` or the response is served as `application/octet-stream`.

**Configuration split**:
- `application.yaml` — Lambda-safe base config only (region, app name). No local or dev values ever go here.
- `application-local.yaml` — loaded when `local` profile is active. Contains LocalStack endpoint, dummy credentials, and `app.dynamodb.create-table: true`. Deployment pipelines inject their own overrides; the app never auto-activates any profile.

## DynamoDB Best Practices (Spring Cloud AWS)

### Entity mapping
```java
@Data
@DynamoDbBean                  // required — marks class for Enhanced Client mapping
@TableName(name = "todos")     // custom annotation — see note below
public class Todo {
    @Getter(onMethod_ = {@DynamoDbPartitionKey})  // Lombok + DynamoDB annotation together
    private String id;
    // Instant and List<String> are supported natively by the Enhanced Client default converters
}
```

**`@DynamoDbTable` does not exist** in the AWS Enhanced Client SDK. Use the custom `@TableName(name="...")` annotation in `utils/TableName.java`. `TableNameResolver` (implements `DynamoDbTableNameResolver`) reads it and falls back to snake_case class name. Spring Cloud AWS auto-discovers any `DynamoDbTableNameResolver` bean.

### Table creation
The `createTodoTable` `ApplicationRunner` in `TodoFunctionApplication` is gated with `@ConditionalOnProperty("app.dynamodb.create-table")`:
- In Lambda: table must already exist — do not set this property.
- The runner catches `ResourceInUseException` so it is safe to call on every cold start if needed.
- Do **not** set this property via `DynamicPropertyRegistrar` in tests — see testing section for why.

## Testcontainers Best Practices

### Why `GenericContainer` instead of the LocalStack module
`testcontainers:localstack` requires separate version management (not in Spring Boot BOM as of 4.x). Use plain `GenericContainer` with the `localstack/localstack:3` image — same result, zero extra dependency:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-testcontainers</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
```

### Container lifecycle in `@TestConfiguration`
```java
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    // Static field + static initializer guarantees the container is started
    // BEFORE the Spring context begins. If you start it lazily inside a @Bean method,
    // TestcontainersLifecycleBeanPostProcessor skips start() because the bean is
    // "currently in creation" during the DynamicPropertyRegistrar phase.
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

    // Expose as a @Bean so Spring Boot manages stop() on context close.
    @Bean
    GenericContainer<?> localStack() { return localStack; }
```

### `DynamicPropertyRegistrar` vs `@DynamicPropertySource` — critical ordering constraint
`DynamicPropertyRegistrar` (Spring Framework 6.2 / Boot 3.2+) lets you register dynamic properties as a bean rather than a static method. **But it cannot influence `@ConditionalOnProperty` decisions.** Spring evaluates `@ConditionalOnProperty` during `ConfigurationClassPostProcessor` (a `BeanDefinitionRegistryPostProcessor`) which always runs before `DynamicPropertyRegistrar` beans are instantiated and called.

Use `DynamicPropertyRegistrar` only for properties that affect runtime behavior (client endpoints, credentials). For anything guarding a `@ConditionalOnProperty` bean, use a dedicated bean in the test configuration instead:

```java
// In TestcontainersConfiguration — creates table without relying on @ConditionalOnProperty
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
```

### Wiring connection properties
```java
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
```

## Testing Best Practices

### `RestTestClient` (Spring Boot 4.x)
Spring Boot 4.x ships `RestTestClient` as the successor to `WebTestClient` for servlet-based tests. Usage:
```java
@SpringBootTest                  // full context, real HTTP on random port
@Import(TestcontainersConfiguration.class)
@AutoConfigureRestTestClient     // configures RestTestClient pointing at the test server
class TodoFunctionApplicationTests {

    @Autowired
    RestTestClient client;       // no @BeforeEach setup needed
```

### Assertions
Always use AssertJ (`assertThat(...)`) — never bare `assert` keyword or JUnit `assertEquals`.
```java
assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(created.getUpdatedAt());
```

### HTTPie snippets for manual testing
```bash
# Create with tags (use := for raw JSON values — arrays, booleans, numbers)
http POST :8080/todo title="Buy groceries" priority="HIGH" tags:='["work","urgent"]'

# Patch a single field
http PATCH :8080/todo/{id} status="COMPLETED"

# Get all distinct tags across todos
http :8080/todo/tags
```

### `TestTodoFunctionApplication` — local dev runner
`TestTodoFunctionApplication` in `src/test` boots the real app with `TestcontainersConfiguration` applied, so LocalStack starts automatically and the DynamoDB table is created. No docker-compose or profile activation needed. Run it directly from the IDE or with `./mvnw spring-boot:test-run`.
