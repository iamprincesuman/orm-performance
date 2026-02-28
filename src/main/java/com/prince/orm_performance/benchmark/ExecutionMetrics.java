package com.prince.orm_performance.benchmark;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Comprehensive execution metrics for benchmarking ORM strategies.
 * 
 * INTERVIEW TALKING POINTS:
 * 1. Memory Delta: Shows how much heap was consumed during operation
 * 2. GC Count Delta: Indicates allocation pressure (more GCs = more short-lived objects)
 * 3. GC Time: Directly impacts application throughput (STW pauses)
 * 4. Peak Heap Usage: Maximum memory footprint during execution
 * 5. Query Count: Reveals N+1 problem (should be 1 for optimal, N+1 for naive)
 */
@Data
@Builder
public class ExecutionMetrics {

    private String strategy;
    private String description;
    
    // Timing
    private long executionTimeMs;
    
    // Memory metrics
    private long memoryBeforeMB;
    private long memoryAfterMB;
    private long memoryDeltaMB;
    private long peakHeapUsageMB;
    private double heapUsagePercent;
    
    // GC metrics - KEY for demonstrating GC pressure
    private long gcCountBefore;
    private long gcCountAfter;
    private long gcCountDelta;
    private long gcTimeBefore;
    private long gcTimeAfter;
    private long gcTimeDeltaMs;
    
    // Per-collector GC stats (Young vs Old)
    private Map<String, GcCollectorMetrics> gcCollectorStats;
    
    // Database metrics
    private int recordsProcessed;
    private int estimatedQueryCount;
    
    // Throughput calculation
    private double recordsPerSecond;
    private double gcOverheadPercent;
    
    @Data
    @Builder
    public static class GcCollectorMetrics {
        private String collectorName;
        private long countBefore;
        private long countAfter;
        private long countDelta;
        private long timeBefore;
        private long timeAfter;
        private long timeDeltaMs;
    }
}