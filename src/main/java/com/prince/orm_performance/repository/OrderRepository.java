package com.prince.orm_performance.repository;

import com.prince.orm_performance.entity.Order;
import org.springframework.data.jpa.repository.*;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.*;

import java.util.List;
import java.util.stream.Stream;

/**
 * Order Repository - Demonstrates different query patterns
 * 
 * INTERVIEW TALKING POINTS:
 * 1. findAll() - Simple but causes N+1 when accessing lazy collections
 * 2. findAllWithItems() - JOIN FETCH solves N+1 but loads everything at once
 * 3. findAllWithItemsPaginated() - Pagination helps but JOIN FETCH + pagination has issues
 * 4. streamAll() - Memory efficient for huge datasets (cursor-based)
 * 5. Bulk operations bypass persistence context (be careful with cache!)
 */
@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    // ============= QUERY PATTERNS FOR N+1 DEMONSTRATION =============
    
    /**
     * JOIN FETCH - Solves N+1 by fetching orders AND items in ONE query.
     * TRADE-OFF: Loads EVERYTHING into memory at once (memory spike)
     * 
     * Generated SQL:
     * SELECT o.*, i.* FROM orders o 
     * LEFT JOIN order_items i ON o.id = i.order_id
     */
    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items")
    List<Order> findAllWithItems();

    /**
     * Paginated query - Returns orders in batches.
     * NOTE: Cannot use JOIN FETCH with pagination directly (Hibernate warning)
     * "HHH90003004: firstResult/maxResults specified with collection fetch"
     */
    Page<Order> findAll(Pageable pageable);
    
    /**
     * Stream-based query - For very large datasets.
     * Uses database cursor, processes one row at a time.
     * MUST be used within @Transactional with read-only connection.
     */
    @Query("SELECT o FROM Order o")
    @QueryHints(@QueryHint(name = "org.hibernate.fetchSize", value = "500"))
    Stream<Order> streamAll();

    /**
     * Count orders by status - useful for progress tracking.
     */
    long countByStatus(String status);

    // ============= BULK OPERATIONS =============
    
    /**
     * JPQL Bulk Update - Executes single UPDATE statement.
     * WARNING: Bypasses persistence context! Cached entities become stale.
     * MUST call entityManager.clear() after bulk operations.
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Order o SET o.status = :newStatus WHERE o.status = :oldStatus")
    int bulkUpdateStatus(String oldStatus, String newStatus);

    /**
     * Native SQL Bulk Update - Even more efficient, bypasses JPQL parsing.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE orders SET status = :newStatus WHERE status = :oldStatus",
            nativeQuery = true)
    int nativeBulkUpdate(String oldStatus, String newStatus);

    /**
     * Bulk Delete - Single DELETE statement.
     * Much faster than loading entities and calling delete() on each.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM Order o WHERE o.status = :status")
    int bulkDeleteByStatus(String status);

    /**
     * Reset all orders to NEW status for re-running benchmarks.
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Order o SET o.status = 'NEW'")
    int resetAllOrdersStatus();
}
