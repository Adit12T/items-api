package com.example.items;

import java.util.List;
import java.util.Optional;

/** Storage port. DynamoDB in prod, in-memory fake in tests. */
public interface ItemRepository {
    void save(Item item);
    Optional<Item> findById(String id);
    List<Item> findAll(int limit);
    boolean delete(String id);
}
