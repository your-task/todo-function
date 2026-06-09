package net.fulstack1o1.todo_function;

import io.awspring.cloud.dynamodb.DynamoDbTableNameResolver;
import io.awspring.cloud.dynamodb.DynamoDbTemplate;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.ScanEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootApplication
public class TodoFunctionApplication {

    public static void main(String[] args) {
        SpringApplication.run(TodoFunctionApplication.class, args);
    }

    @Bean
    @ConditionalOnProperty("app.dynamodb.create-table")
    ApplicationRunner createTodoTable(DynamoDbClient dynamoDbClient, DynamoDbTableNameResolver tableNameResolver) {
        return args -> {
            try {
                dynamoDbClient.createTable(r -> r
                    .tableName(tableNameResolver.resolve(Todo.class))
                    .attributeDefinitions(a -> a.attributeName("id").attributeType(ScalarAttributeType.S))
                    .keySchema(k -> k.attributeName("id").keyType(KeyType.HASH))
                    .billingMode(BillingMode.PAY_PER_REQUEST));
            } catch (ResourceInUseException _) {}
        };
    }

    @Bean
    RouterFunction<ServerResponse> routerFunction(DynamoDbTemplate dynamoDbTemplate) {
        return RouterFunctions
            .route()
            .path("/todo", b -> b
                .GET("/tags", req -> {
                    var tags = dynamoDbTemplate
                        .scan(ScanEnhancedRequest.builder().build(), Todo.class)
                        .stream()
                        .flatMap(page -> page.items().stream())
                        .filter(t -> t.getTags() != null)
                        .flatMap(t -> t.getTags().stream())
                        .distinct()
                        .sorted()
                        .toList();
                    return ServerResponse.ok().contentType(APPLICATION_JSON).body(tags);
                })
                .GET("", req -> {
                    var q        = req.param("q").map(String::toLowerCase).orElse(null);
                    var tag      = req.param("tag").map(String::toLowerCase).orElse(null);
                    var status   = req.param("status").map(String::toLowerCase).orElse(null);
                    var priority = req.param("priority").map(String::toLowerCase).orElse(null);
                    var dueDate  = req.param("dueDate").map(String::toLowerCase).orElse(null);
                    var todos = dynamoDbTemplate
                        .scan(ScanEnhancedRequest.builder().build(), Todo.class)
                        .stream()
                        .flatMap(page -> page.items().stream())
                        .filter(t -> {
                            boolean matchesQ        = q == null        || q.isBlank()        || (t.getTitle() != null && t.getTitle().toLowerCase().contains(q)) || (t.getDescription() != null && t.getDescription().toLowerCase().contains(q));
                            boolean matchesTag      = tag == null      || tag.isBlank()      || (t.getTags() != null && t.getTags().stream().anyMatch(s -> s.toLowerCase().contains(tag)));
                            boolean matchesStatus   = status == null   || status.isBlank()   || (t.getStatus() != null && t.getStatus().toLowerCase().contains(status));
                            boolean matchesPriority = priority == null || priority.isBlank() || (t.getPriority() != null && t.getPriority().toLowerCase().contains(priority));
                            boolean matchesDueDate  = dueDate == null  || dueDate.isBlank()  || (t.getDueDate() != null && t.getDueDate().toLowerCase().contains(dueDate));
                            return matchesQ && matchesTag && matchesStatus && matchesPriority && matchesDueDate;
                        })
                        .toList();
                    return ServerResponse.ok().contentType(APPLICATION_JSON).body(todos);
                })
                .POST("", req -> {
                    var todo = req.body(Todo.class);
                    var now = Instant.now();
                    todo.setId(UUID.randomUUID().toString());
                    todo.setStatus(todo.getStatus() != null ? todo.getStatus() : "PENDING");
                    todo.setPriority(todo.getPriority() != null ? todo.getPriority() : "LOW");
                    todo.setCreatedAt(now);
                    todo.setUpdatedAt(now);
                    dynamoDbTemplate.save(todo);
                    return ServerResponse.status(HttpStatus.CREATED).contentType(APPLICATION_JSON).body(todo);
                })
                .GET("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var todo = dynamoDbTemplate.load(Key.builder().partitionValue(id).build(), Todo.class);
                    return todo != null
                        ? ServerResponse.ok().contentType(APPLICATION_JSON).body(todo)
                        : ServerResponse.notFound().build();
                })
                .PUT("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var existing = dynamoDbTemplate.load(Key.builder().partitionValue(id).build(), Todo.class);
                    if (existing == null) return ServerResponse.notFound().build();
                    var update = req.body(Todo.class);
                    update.setId(id);
                    update.setCreatedAt(existing.getCreatedAt());
                    update.setUpdatedAt(Instant.now());
                    dynamoDbTemplate.save(update);
                    return ServerResponse.ok().contentType(APPLICATION_JSON).body(update);
                })
                .PATCH("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var existing = dynamoDbTemplate.load(Key.builder().partitionValue(id).build(), Todo.class);
                    if (existing == null) return ServerResponse.notFound().build();
                    var patch = req.body(Todo.class);
                    if (patch.getTitle() != null)       existing.setTitle(patch.getTitle());
                    if (patch.getDescription() != null) existing.setDescription(patch.getDescription());
                    if (patch.getStatus() != null)      existing.setStatus(patch.getStatus());
                    if (patch.getPriority() != null)    existing.setPriority(patch.getPriority());
                    if (patch.getDueDate() != null)     existing.setDueDate(patch.getDueDate());
                    if (patch.getTags() != null)        existing.setTags(patch.getTags());
                    existing.setUpdatedAt(Instant.now());
                    dynamoDbTemplate.save(existing);
                    return ServerResponse.ok().contentType(APPLICATION_JSON).body(existing);
                })
                .DELETE("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var todo = new Todo();
                    todo.setId(id);
                    dynamoDbTemplate.delete(todo);
                    return ServerResponse.noContent().build();
                })
            )
            .build();
    }
}
