package com.prince.orm_performance.reprocessing;

import com.prince.orm_performance.entity.Order;
import com.prince.orm_performance.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * NAIVE STRATEGY - Demonstrates the PROBLEM
 * 
 * JVM MEMORY IMPACT:
 * 1. findAll() loads ALL orders into Persistence Context (1st level cache)
 * 2. Each order.getItems().size() triggers a SEPARATE SELECT (N+1 problem)
 * 3. All Order + OrderItem objects stay in heap until transaction ends
 * 4. With 40K orders * 25 items = 1M+ objects consuming heap
 * 5. Long transaction = objects survive Minor GCs = premature promotion to Old Gen
 * 
 * GC BEHAVIOR TO OBSERVE IN JCONSOLE:
 * - Eden space fills rapidly (high allocation rate)
 * - Frequent Minor GC (Young Gen collections)
 * - Objects promoted to Survivor, then Old Gen
 * - Eventually Old Gen fills, triggering Full GC
 * - Full GC causes long STW (Stop-The-World) pauses
 * 
 * QUERY PATTERN:
 * SELECT * FROM orders                          -- 1 query
 * SELECT * FROM order_items WHERE order_id = 1  -- +1 query per order
 * SELECT * FROM order_items WHERE order_id = 2  -- +1 query per order
 * ... (40,000 more queries!)
 * TOTAL: 1 + 40,000 = 40,001 queries (N+1 problem!)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NaiveStrategy implements ReprocessingStrategy {

    private final OrderRepository repository;

    @Override
    @Transactional
    public int execute() {
        log.warn("⚠️ Executing NAIVE strategy - this will cause N+1 queries and memory bloat!");
        
        // PROBLEM 1: Loads ALL orders at once - unbounded query
        List<Order> orders = repository.findAll();
        log.info("Loaded {} orders into persistence context", orders.size());

        int processed = 0;
        for (Order order : orders) {
            // PROBLEM 2: Each access triggers a separate SELECT (N+1)
            // This also loads OrderItems into the persistence context
            int itemCount = order.getItems().size();
            
            // PROBLEM 3: All objects stay in memory (no clear())
            order.setStatus("PROCESSED");
            
            // Simulate business logic processing time
            simulateWork();
            processed++;
            
            if (processed % 5000 == 0) {
                log.info("Processed {}/{} orders... (items loaded per order: ~{})", 
                        processed, orders.size(), itemCount);
            }
        }
        
        log.info("✓ Naive processing complete: {} orders", processed);
        return processed;
    }

    @Override
    public String name() {
        return "NAIVE_N+1_FULL_GRAPH";
    }

    @Override
    public String description() {
        return "Loads all orders, triggers N+1 queries, retains full object graph in memory";
    }

    @Override
    public int estimatedQueryCount(int recordCount) {
        // 1 query for orders + 1 query per order for items = N+1
        return 1 + recordCount;
    }

    private void simulateWork() {
        try { 
            Thread.sleep(1); 
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}