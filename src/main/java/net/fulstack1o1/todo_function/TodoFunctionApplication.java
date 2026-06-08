package net.fulstack1o1.todo_function;

import io.awspring.cloud.dynamodb.DynamoDbTemplate;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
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

import java.util.UUID;

@SpringBootApplication
public class TodoFunctionApplication {

    public static void main(String[] args) {
        SpringApplication.run(TodoFunctionApplication.class, args);
    }

    @Bean
    ApplicationRunner createTodoTable(DynamoDbClient dynamoDbClient) {
        return args -> {
            try {
                dynamoDbClient.createTable(r -> r
                    .tableName("todos")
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
                .GET("", req -> {
                    var todos = dynamoDbTemplate
                        .scan(ScanEnhancedRequest.builder().build(), Todo.class)
                        .stream()
                        .flatMap(page -> page.items().stream())
                        .toList();
                    return ServerResponse.ok().body(todos);
                })
                .POST("", req -> {
                    var todo = req.body(Todo.class);
                    todo.setId(UUID.randomUUID().toString());
                    dynamoDbTemplate.save(todo);
                    return ServerResponse.status(HttpStatus.CREATED).body(todo);
                })
                .GET("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var todo = dynamoDbTemplate.load(Key.builder().partitionValue(id).build(), Todo.class);
                    return todo != null
                        ? ServerResponse.ok().body(todo)
                        : ServerResponse.notFound().build();
                })
                .PUT("/{id}", req -> {
                    var id = req.pathVariable("id");
                    var todo = req.body(Todo.class);
                    todo.setId(id);
                    dynamoDbTemplate.save(todo);
                    return ServerResponse.ok().body(todo);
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
