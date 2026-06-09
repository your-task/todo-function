package net.fulstack1o1.todo_function;

import lombok.Data;
import lombok.Getter;
import net.fulstack1o1.todo_function.utils.TableName;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.time.Instant;
import java.util.List;

@Data
@DynamoDbBean
@TableName(name = "todos")
public class Todo {

    @Getter(onMethod_ = {@DynamoDbPartitionKey})
    private String id;

    private String title;
    private String description;

    /** PENDING | IN_PROGRESS | COMPLETED | CANCELLED */
    private String status;

    /** LOW | MEDIUM | HIGH */
    private String priority;

    /** ISO-8601 date e.g. 2026-06-15 */
    private String dueDate;

    private List<String> tags;

    private Instant createdAt;
    private Instant updatedAt;
}
