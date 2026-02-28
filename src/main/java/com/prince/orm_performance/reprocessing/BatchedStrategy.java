package com.prince.orm_performance.reprocessing;

import com.prince.orm_performance.entity.Order;
import com.prince.orm_performance.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;

/**
 * BATCHED STRATEGY - Demonstrates the SOLUTION
 * 
 * KEY FIX: Process data in controlled batches + clear persistence context
 * 
 * JVM MEMORY IMPACT:
 * 1. Only BATCH_SIZE orders in memory at any time (bounded)
 * 2. flush() writes changes to DB
 * 3. clear() releases all managed entities from persistence context
 * 4. Objects become eligible for GC immediately after batch
 * 5. Memory stays flat - no accumulation, no premature promotion
 * 
 * GC BEHAVIOR TO OBSERVE IN JCONSOLE:
 * - Eden space shows sawtooth pattern (fill, GC, fill, GC)
 * - Objects are collected in Minor GC (don't survive to Old Gen)
 * - Old Gen stays relatively flat
 * - No Full GC triggered (or very few)
 * - Consistent, predictable memory usage
 * 
 * QUERY PATTERN (still N+1 per batch, but memory bounded):
 * SELECT * FROM orders LIMIT 500 OFFSET 0
 * SELECT * FROM order_items WHERE order_id IN (1,2,3...)  -- batch 1 items
 * [flush + clear - memory released]
 * SELECT * FROM orders LIMIT 500 OFFSET 500
 * ... repeat
 * 
 * PRODUCTION BEST PRACTICE:
 * - Batch size tuned to available heap (typically 500-2000)
 * - Combined with JOIN FETCH or @BatchSize for even better performance
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BatchedStrategy implements ReprocessingStrategy {

    private static final int BATCH_SIZE = 500;
    
    private final OrderRepository repository;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public int execute() {
        log.info("✓ Executing BATCHED strategy with batch size: {}", BATCH_SIZE);
        
        int page = 0;
        int totalProcessed = 0;
        Page<Order> result;

        do {
            // Fetch one batch at a time
            result = repository.findAll(PageRequest.of(page, BATCH_SIZE));
            
            for (Order order : result.getContent()) {
                // Still triggers individual query per order (N+1 within batch)
                // But memory is bounded because we clear() after each batch
                order.getItems().size();
                order.setStatus("PROCESSED");
            }

            // KEY FIX #1: Flush pending changes to database
            entityManager.flush();
            
            // KEY FIX #2: Clear persistence context - releases all managed entities
            // This is what prevents memory accumulation!
            entityManager.clear();
            
            totalProcessed += result.getNumberOfElements();
            log.debug("Batch {} complete: processed {} orders (total: {})", 
                    page + 1, result.getNumberOfElements(), totalProcessed);
            
            page++;
        } while (result.hasNext());
        
        log.info("✓ Batched processing complete: {} orders in {} batches", 
                totalProcessed, page);
        return totalProcessed;
    }

    @Override
    public String name() {
        return "BATCHED_FLUSH_CLEAR";
    }

    @Override
    public String description() {
        return "Processes in " + BATCH_SIZE + "-record batches with flush()+clear() to prevent memory bloat";
    }

    @Override
    public int estimatedQueryCount(int recordCount) {
        // Number of batches * 2 (one for orders page, one for items access per batch)
        // Plus N+1 within each batch
        int batches = (int) Math.ceil((double) recordCount / BATCH_SIZE);
        return batches + recordCount; // Approximate: batches for pagination + N+1 for items
    }
}