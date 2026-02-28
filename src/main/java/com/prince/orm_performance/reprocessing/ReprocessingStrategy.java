package com.prince.orm_performance.reprocessing;

/**
 * Strategy interface for different data processing approaches.
 * Each implementation demonstrates different ORM patterns and their JVM impact.
 * 
 * INTERVIEW CONTEXT:
 * Strategy Pattern allows comparing different approaches:
 * - Naive: Full graph loading, causes N+1 and memory bloat
 * - JoinFetch: Single query, but loads everything at once
 * - Batched: Controlled memory via pagination + clear()
 * - Streaming: ResultSet streaming for very large datasets
 */
public interface ReprocessingStrategy {
    
    /**
     * Executes the strategy and returns number of records processed.
     */
    int execute();
    
    /**
     * Strategy name for identification.
     */
    String name();
    
    /**
     * Human-readable description of what this strategy demonstrates.
     */
    String description();
    
    /**
     * Estimates the number of SQL queries executed.
     * Naive: 1 (orders) + N (items per order) = N+1
     * JoinFetch: 1 (single join query)
     * Batched: ceil(total/batchSize) * 2 (orders + items per batch)
     */
    int estimatedQueryCount(int recordCount);
}
