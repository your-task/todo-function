package net.fulstack1o1.todo_function;

import org.springframework.boot.SpringApplication;

public class TestTodoFunctionApplication {

	public static void main(String[] args) {
		SpringApplication.from(TodoFunctionApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
