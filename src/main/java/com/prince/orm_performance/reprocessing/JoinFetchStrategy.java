package com.prince.orm_performance.reprocessing;

import com.prince.orm_performance.entity.Order;
import com.prince.orm_performance.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * JOIN FETCH STRATEGY - Solves N+1 but has memory trade-off
 * 
 * KEY BENEFIT: Single SQL query fetches orders AND items together
 * 
 * JVM MEMORY IMPACT:
 * 1. One query loads ALL data (no N+1 problem)
 * 2. BUT all Order + OrderItem objects loaded at once
 * 3. With 40K orders * 25 items = huge result set in memory
 * 4. Better than N+1 for small-medium datasets
 * 5. For large datasets, combine with batching
 * 
 * QUERY PATTERN:
 * SELECT DISTINCT o.*, i.* FROM orders o 
 * LEFT JOIN order_items i ON o.id = i.order_id
 * -- Just 1 query! No N+1
 * 
 * GC BEHAVIOR TO OBSERVE IN JCONSOLE:
 * - Initial memory spike (all data loaded at once)
 * - Less GC activity than N+1 (fewer object allocations over time)
 * - But higher peak memory usage
 * - Good for: small-medium datasets, read-heavy operations
 * - Bad for: very large datasets (OOM risk)
 * 
 * INTERVIEW POINT:
 * "We started with JOIN FETCH to fix N+1, but with 1M+ records it caused OOM.
 * So we combined it with batching and pagination for the final solution."
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JoinFetchStrategy implements ReprocessingStrategy {

    private final OrderRepository repository;

    @Override
    @Transactional
    public int execute() {
        log.info("✓ Executing JOIN FETCH strategy - single query, but loads all data at once");
        
        // Single query with JOIN FETCH - no N+1!
        // But ALL orders and items are loaded into memory
        List<Order> orders = repository.findAllWithItems();
        log.info("Loaded {} orders with items in single query", orders.size());

        int processed = 0;
        for (Order order : orders) {
            // Items already loaded - no additional query!
            int itemCount = order.getItems().size();
            order.setStatus("PROCESSED");
            
            simulateWork();
            processed++;
            
            if (processed % 5000 == 0) {
                log.info("Processed {}/{} orders (items pre-loaded: {})", 
                        processed, orders.size(), itemCount);
            }
        }
        
        log.info("✓ Join fetch processing complete: {} orders", processed);
        return processed;
    }

    @Override
    public String name() {
        return "JOIN_FETCH_SINGLE_QUERY";
    }

    @Override
    public String description() {
        return "Uses JOIN FETCH to load orders+items in 1 query. Eliminates N+1 but high memory usage.";
    }

    @Override
    public int estimatedQueryCount(int recordCount) {
        // Just 1 query! This is the key benefit
        return 1;
    }

    private void simulateWork() {
        try { 
            Thread.sleep(1); 
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
