package com.example.items;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * One Lambda for all routes of the REST API:
 *   POST   /items        create
 *   GET    /items        list
 *   GET    /items/{id}   read
 *   PUT    /items/{id}   update
 *   DELETE /items/{id}   delete
 */
public class ItemHandler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private static final Map<String, String> HEADERS = Map.of(
            "Content-Type", "application/json",
            "X-Content-Type-Options", "nosniff",
            "Cache-Control", "no-store");
    private static final Pattern UUID_PATTERN =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    static final int MAX_BODY_CHARS = 10_000;
    static final int MAX_NAME_CHARS = 200;
    static final double MAX_PRICE = 1_000_000;

    private final ItemRepository repo;

    /** Used by Lambda. */
    public ItemHandler() {
        this(new DynamoItemRepository(System.getenv("TABLE_NAME")));
    }

    /** Used by tests. */
    public ItemHandler(ItemRepository repo) {
        this.repo = repo;
    }

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent req, Context ctx) {
        String id = req.getPathParameters() == null ? null : req.getPathParameters().get("id");
        try {
            if (id != null && !UUID_PATTERN.matcher(id).matches()) {
                return error(404, "Item not found"); // ids are UUIDs; reject anything else before DynamoDB
            }
            if (req.getHttpMethod() == null) {
                return error(405, "Method not allowed");
            }
            return switch (req.getHttpMethod()) {
                case "POST" -> create(req.getBody());
                case "GET" -> id == null ? list(req.getQueryStringParameters()) : get(id);
                case "PUT" -> update(id, req.getBody());
                case "DELETE" -> delete(id);
                default -> error(405, "Method not allowed");
            };
        } catch (BadRequest e) {
            return error(400, e.getMessage());
        } catch (Exception e) {
            if (ctx != null) ctx.getLogger().log("ERROR " + e.getClass().getName());
            return error(500, "Internal server error");
        }
    }

    private APIGatewayProxyResponseEvent create(String body) {
        Item item = parse(body);
        String now = Instant.now().toString();
        item.setId(UUID.randomUUID().toString());
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        repo.save(item);
        return ok(201, item);
    }

    private APIGatewayProxyResponseEvent list(Map<String, String> query) {
        int limit = 50;
        if (query != null && query.get("limit") != null) {
            try {
                limit = Math.min(Math.max(Integer.parseInt(query.get("limit")), 1), 100);
            } catch (NumberFormatException e) {
                throw new BadRequest("limit must be a number");
            }
        }
        return ok(200, repo.findAll(limit));
    }

    private APIGatewayProxyResponseEvent get(String id) {
        return repo.findById(id).map(i -> ok(200, i)).orElseGet(() -> error(404, "Item not found"));
    }

    private APIGatewayProxyResponseEvent update(String id, String body) {
        if (id == null) throw new BadRequest("id is required");
        Item existing = repo.findById(id).orElse(null);
        if (existing == null) return error(404, "Item not found");
        Item in = parse(body);
        existing.setName(in.getName());
        existing.setPrice(in.getPrice());
        existing.setUpdatedAt(Instant.now().toString());
        repo.save(existing);
        return ok(200, existing);
    }

    private APIGatewayProxyResponseEvent delete(String id) {
        if (id == null) throw new BadRequest("id is required");
        return repo.delete(id) ? new APIGatewayProxyResponseEvent().withStatusCode(204).withHeaders(HEADERS)
                : error(404, "Item not found");
    }

    // ---- helpers ----

    private static Item parse(String body) {
        if (body == null || body.isBlank()) throw new BadRequest("Request body is required");
        if (body.length() > MAX_BODY_CHARS) throw new BadRequest("Request body is too large");
        Item item;
        try {
            item = JSON.readValue(body, Item.class);
        } catch (JsonProcessingException e) {
            throw new BadRequest("Invalid JSON");
        }
        if (item.getName() == null || item.getName().isBlank()) throw new BadRequest("name is required");
        if (item.getName().length() > MAX_NAME_CHARS) throw new BadRequest("name must be at most " + MAX_NAME_CHARS + " characters");
        Double price = item.getPrice();
        if (price == null || !Double.isFinite(price) || price < 0 || price > MAX_PRICE) {
            throw new BadRequest("price must be between 0 and " + (long) MAX_PRICE);
        }
        // Only name and price come from the client; id and timestamps are set by the server.
        Item clean = new Item();
        clean.setName(item.getName().strip());
        clean.setPrice(price);
        return clean;
    }

    private static APIGatewayProxyResponseEvent ok(int status, Object body) {
        try {
            return new APIGatewayProxyResponseEvent().withStatusCode(status).withHeaders(HEADERS)
                    .withBody(JSON.writeValueAsString(body));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static APIGatewayProxyResponseEvent error(int status, String msg) {
        return ok(status, Map.of("error", msg));
    }

    private static final class BadRequest extends RuntimeException {
        BadRequest(String msg) { super(msg); }
    }
}
