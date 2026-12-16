package com.example.items;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ItemHandlerTest {

    /** In-memory fake: no AWS needed for unit tests. */
    static class FakeRepo implements ItemRepository {
        final Map<String, Item> data = new LinkedHashMap<>();
        public void save(Item i) { data.put(i.getId(), i); }
        public Optional<Item> findById(String id) { return Optional.ofNullable(data.get(id)); }
        public List<Item> findAll(int limit) { return data.values().stream().limit(limit).toList(); }
        public boolean delete(String id) { return data.remove(id) != null; }
    }

    FakeRepo repo;
    ItemHandler handler;

    @BeforeEach
    void setUp() {
        repo = new FakeRepo();
        handler = new ItemHandler(repo);
    }

    private APIGatewayProxyResponseEvent call(String method, String id, String body) {
        var req = new APIGatewayProxyRequestEvent().withHttpMethod(method).withBody(body);
        if (id != null) req.setPathParameters(Map.of("id", id));
        return handler.handleRequest(req, null);
    }

    @Test
    void crudFlow() {
        var created = call("POST", null, "{\"name\":\"Pen\",\"price\":2.5}");
        assertEquals(201, created.getStatusCode());
        String id = repo.data.keySet().iterator().next();

        assertEquals(200, call("GET", id, null).getStatusCode());
        assertEquals(200, call("GET", null, null).getStatusCode());

        var updated = call("PUT", id, "{\"name\":\"Pencil\",\"price\":1.0}");
        assertEquals(200, updated.getStatusCode());
        assertEquals("Pencil", repo.data.get(id).getName());

        assertEquals(204, call("DELETE", id, null).getStatusCode());
        assertEquals(404, call("GET", id, null).getStatusCode());
    }

    @Test
    void clientCannotChooseIdOrTimestamps() {
        call("POST", null, "{\"id\":\"../../x\",\"name\":\"Pen\",\"price\":1,\"createdAt\":\"1999\"}");
        Item saved = repo.data.values().iterator().next();
        assertNotEquals("../../x", saved.getId());
        assertNotEquals("1999", saved.getCreatedAt());
    }

    @Test
    void securityHeadersOnEveryResponse() {
        var res = call("GET", null, null);
        assertEquals("nosniff", res.getHeaders().get("X-Content-Type-Options"));
        assertEquals("no-store", res.getHeaders().get("Cache-Control"));
    }

    @Test
    void validation() {
        assertEquals(400, call("POST", null, "{\"price\":1}").getStatusCode());
        assertEquals(400, call("POST", null, "not json").getStatusCode());
        assertEquals(400, call("POST", null, "{\"name\":\"x\",\"price\":-1}").getStatusCode());
        assertEquals(404, call("PUT", "missing", "{\"name\":\"x\",\"price\":1}").getStatusCode());
        assertEquals(400, call("POST", null, "{\"name\":\"" + "a".repeat(201) + "\",\"price\":1}").getStatusCode());
        assertEquals(400, call("POST", null, "{\"name\":\"x\",\"price\":1e9}").getStatusCode());
        assertEquals(400, call("POST", null, "x".repeat(ItemHandler.MAX_BODY_CHARS + 1)).getStatusCode());
        assertEquals(405, call(null, null, null).getStatusCode());
        assertEquals(405, call("PATCH", null, null).getStatusCode());
    }
}
