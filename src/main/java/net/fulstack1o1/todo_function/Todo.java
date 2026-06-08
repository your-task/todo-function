package net.fulstack1o1.todo_function;

import lombok.Data;
import lombok.Getter;
import net.fulstack1o1.todo_function.utils.TableName;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

@Data
@DynamoDbBean
@TableName(name = "todos")
public class Todo {

    @Getter(onMethod_ = {@DynamoDbPartitionKey})
    private String id;
    private String name;
    private String description;
}
