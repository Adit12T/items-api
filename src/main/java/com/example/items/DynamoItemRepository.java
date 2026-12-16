package com.example.items;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.ScanEnhancedRequest;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.util.List;
import java.util.Optional;

public class DynamoItemRepository implements ItemRepository {

    // Static: created once per Lambda container (and captured by SnapStart).
    private static final TableSchema<Item> SCHEMA = TableSchema.fromBean(Item.class);

    private final DynamoDbTable<Item> table;

    public DynamoItemRepository(String tableName) {
        DynamoDbClient ddb = DynamoDbClient.builder()
                .httpClient(UrlConnectionHttpClient.create())
                .build(); // region + credentials come from the Lambda environment
        this.table = DynamoDbEnhancedClient.builder().dynamoDbClient(ddb).build()
                .table(tableName, SCHEMA);
    }

    @Override
    public void save(Item item) {
        table.putItem(item);
    }

    @Override
    public Optional<Item> findById(String id) {
        return Optional.ofNullable(table.getItem(Key.builder().partitionValue(id).build()));
    }

    @Override
    public List<Item> findAll(int limit) {
        // Scan is fine for small tables / demos. Use Query + GSI for large data.
        return table.scan(ScanEnhancedRequest.builder().limit(limit).build())
                .items().stream().limit(limit).toList();
    }

    @Override
    public boolean delete(String id) {
        return table.deleteItem(Key.builder().partitionValue(id).build()) != null;
    }
}
