package com.prince.orm_performance.bulk;

import com.prince.orm_performance.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bulk Operation Service - Demonstrates JPQL bulk operations
 * 
 * INTERVIEW TALKING POINT:
 * JPQL/Native bulk operations bypass the Persistence Context entirely.
 * They execute directly against the database, which means:
 * 1. Entities already loaded in PC become STALE (contain old data)
 * 2. You MUST call entityManager.clear() after bulk operations
 * 3. Or use @Modifying(clearAutomatically = true) on repository methods
 * 
 * WHY USE BULK OPERATIONS:
 * - Much faster than loading entities, modifying, and saving one by one
 * - Single SQL statement instead of N SELECT + N UPDATE
 * - Good for: batch status updates, soft deletes, scheduled cleanups
 * 
 * CAUTION:
 * - No cascade, no lifecycle callbacks (@PreUpdate, etc.)
 * - No optimistic locking validation
 * - Must manage cache invalidation manually
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BulkOperationService {

    private final OrderRepository repository;
    private final EntityManager entityManager;

    /**
     * Demonstrates how bulk operations bypass persistence context.
     * This is a common source of bugs when developers don't understand PC.
     */
    @Transactional
    public void demonstratePersistenceContextBypass() {
        // Load an order into persistence context
        var order = repository.findById(1L).orElseThrow();
        log.info("Before Bulk Update - Status in PC: {}", order.getStatus());

        // Execute bulk update - this goes directly to DB!
        int updated = repository.bulkUpdateStatus("NEW", "BULK_UPDATED");
        log.info("Bulk update affected {} rows", updated);

        // PC still has OLD data - this is the trap!
        log.warn("After Bulk (STALE DATA!): {}", order.getStatus());
        log.warn("⚠️ The entity in memory still shows old value because PC wasn't refreshed!");

        // Clear PC to force re-fetch from DB
        entityManager.clear();

        // Now we get fresh data
        var refreshed = repository.findById(1L).orElseThrow();
        log.info("After clear() - Fresh from DB: {}", refreshed.getStatus());
    }

    /**
     * Efficient bulk status update with proper PC management.
     */
    @Transactional
    public int updateStatusBulk(String fromStatus, String toStatus) {
        log.info("Bulk updating orders from '{}' to '{}'", fromStatus, toStatus);
        
        // clearAutomatically = true on @Modifying handles PC invalidation
        int count = repository.bulkUpdateStatus(fromStatus, toStatus);
        
        log.info("✓ Updated {} orders", count);
        return count;
    }
}