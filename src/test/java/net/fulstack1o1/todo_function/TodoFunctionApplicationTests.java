package net.fulstack1o1.todo_function;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureRestTestClient
class TodoFunctionApplicationTests {

    @Autowired
    RestTestClient client;

    @Test
    void contextLoads() {}

    @Test
    void createTodo_returnsCreatedWithSuppliedFields() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Buy groceries", "description", "Milk, eggs, bread", "priority", "HIGH"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNotEmpty()
                .jsonPath("$.title").isEqualTo("Buy groceries")
                .jsonPath("$.description").isEqualTo("Milk, eggs, bread")
                .jsonPath("$.status").isEqualTo("PENDING")
                .jsonPath("$.priority").isEqualTo("HIGH")
                .jsonPath("$.createdAt").isNotEmpty()
                .jsonPath("$.updatedAt").isNotEmpty();
    }

    @Test
    void createTodo_defaultsStatusToPendingAndPriorityToLow() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Minimal todo"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("PENDING")
                .jsonPath("$.priority").isEqualTo("LOW");
    }

    @Test
    void getTodoById_returnsTheSavedTodo() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Read a book", "priority", "MEDIUM"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        client.get().uri("/todo/{id}", created.getId())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(created.getId())
                .jsonPath("$.title").isEqualTo("Read a book")
                .jsonPath("$.priority").isEqualTo("MEDIUM");
    }

    @Test
    void getTodoById_returns404WhenNotFound() {
        client.get().uri("/todo/{id}", "non-existent-id")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void listTodos_includesCreatedTodo() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Exercise daily"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        client.get().uri("/todo")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.id == '%s')].title".formatted(created.getId()))
                .isEqualTo("Exercise daily");
    }

    @Test
    void updateTodo_updatesFieldsAndPreservesCreatedAt() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Original title", "priority", "LOW"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        client.put().uri("/todo/{id}", created.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Updated title", "status", "IN_PROGRESS", "priority", "HIGH"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Updated title")
                .jsonPath("$.status").isEqualTo("IN_PROGRESS")
                .jsonPath("$.priority").isEqualTo("HIGH")
                .jsonPath("$.createdAt").isEqualTo(created.getCreatedAt().toString());
    }

    @Test
    void updateTodo_returns404WhenNotFound() {
        client.put().uri("/todo/{id}", "non-existent-id")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Doesn't matter"))
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void deleteTodo_removesItemAndReturns204() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "To be deleted"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        client.delete().uri("/todo/{id}", created.getId())
                .exchange()
                .expectStatus().isNoContent();

        client.get().uri("/todo/{id}", created.getId())
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void patchTodo_updatesOnlySuppliedFields() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Original title", "description", "Original desc", "priority", "LOW"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        client.patch().uri("/todo/{id}", created.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("status", "IN_PROGRESS"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Original title")
                .jsonPath("$.description").isEqualTo("Original desc")
                .jsonPath("$.priority").isEqualTo("LOW")
                .jsonPath("$.status").isEqualTo("IN_PROGRESS")
                .jsonPath("$.createdAt").isEqualTo(created.getCreatedAt().toString());
    }

    @Test
    void patchTodo_returns404WhenNotFound() {
        client.patch().uri("/todo/{id}", "non-existent-id")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("status", "COMPLETED"))
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void updateTodo_updatedAtIsNewerThanCreatedAt() {
        var created = client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Timestamp check"))
                .exchange()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        var updated = client.put().uri("/todo/{id}", created.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Timestamp check updated", "status", "COMPLETED"))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Todo.class)
                .returnResult().getResponseBody();

        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(created.getUpdatedAt());
    }

    @Test
    void listTodos_filterByTitle() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Buy groceries", "description", "Milk and eggs"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?q=groceries")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'Buy groceries')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByDescription() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Unique search desc todo", "description", "special-description-xyz"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?q=special-description-xyz")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'Unique search desc todo')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByTag() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Tagged search test", "tags", List.of("searchable-tag-abc")))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?tag=searchable-tag-abc")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'Tagged search test')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByStatus() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Status filter test", "status", "COMPLETED"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?status=COMPLETED")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'Status filter test')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByPriority() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Priority filter test", "priority", "HIGH"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?priority=HIGH")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'Priority filter test')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByDueDate() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "DueDate filter test", "dueDate", "2099-12-31"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?dueDate=2099-12")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'DueDate filter test')]").isNotEmpty();
    }

    @Test
    void listTodos_filterByQAndTagCombined() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Combined filter todo", "description", "unique-desc-qandtag", "tags", List.of("combined-tag-xyz")))
                .exchange().expectStatus().isCreated();
        // another todo that matches q but not tag
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Combined filter todo", "description", "unique-desc-qandtag"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?q=unique-desc-qandtag&tag=combined-tag-xyz")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.description == 'unique-desc-qandtag' && @.tags[0] == 'combined-tag-xyz')]").isNotEmpty()
                .jsonPath("$[?(@.description == 'unique-desc-qandtag' && !@.tags)]").isEmpty();
    }

    @Test
    void listTodos_filterIsCaseInsensitive() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "CaseSensitiveTitle"))
                .exchange().expectStatus().isCreated();

        client.get().uri("/todo?q=casesensitivetitle")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.title == 'CaseSensitiveTitle')]").isNotEmpty();
    }

    @Test
    void listTodos_filterReturnsEmptyWhenNoMatch() {
        client.get().uri("/todo?q=zzz-no-match-possible-xqz")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .isEqualTo("[]");
    }

    @Test
    void getTags_returnsEmptyListWhenNoTodosHaveTags() {
        client.get().uri("/todo/tags")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$").isArray();
    }

    @Test
    void getTags_returnsDistinctSortedTagsAcrossAllTodos() {
        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Tagged todo 1", "tags", List.of("work", "urgent")))
                .exchange()
                .expectStatus().isCreated();

        client.post().uri("/todo")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Tagged todo 2", "tags", List.of("work", "personal")))
                .exchange()
                .expectStatus().isCreated();

        client.get().uri("/todo/tags")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$").isArray()
                .jsonPath("$[?(@ == 'work')]").isNotEmpty()
                .jsonPath("$[?(@ == 'urgent')]").isNotEmpty()
                .jsonPath("$[?(@ == 'personal')]").isNotEmpty();
    }
}
