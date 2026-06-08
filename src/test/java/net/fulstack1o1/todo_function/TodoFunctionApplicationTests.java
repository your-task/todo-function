package net.fulstack1o1.todo_function;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TodoFunctionApplicationTests {

	@Test
	void contextLoads() {
	}

}
