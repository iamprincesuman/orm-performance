package com.prince.orm_performance.util;

import java.lang.management.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Comprehensive JVM Memory and GC Metrics Utility
 * 
 * KEY INTERVIEW POINTS:
 * 1. Tracks Young Gen (Eden, Survivor) and Old Gen memory separately
 * 2. Monitors GC counts to detect frequent collections (GC pressure)
 * 3. GC time tracking shows impact on application throughput
 * 4. Memory pool monitoring reveals premature promotion patterns
 * 
 * WHAT TO OBSERVE IN JCONSOLE:
 * - Eden Space: Rapidly fills during N+1 queries (object allocation)
 * - Survivor Space: Objects promoted here after surviving Minor GC
 * - Old Gen: Should NOT grow during short-lived operations (indicates memory leak or premature promotion)
 * - GC Count: High Minor GC count = allocation pressure; High Major GC = memory pressure
 */
public class JvmMemoryUtil {

    private static final MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();

    public static long usedMemoryMB() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
    }

    public static long heapUsedMB() {
        return memoryBean.getHeapMemoryUsage().getUsed() / (1024 * 1024);
    }

    public static long heapMaxMB() {
        return memoryBean.getHeapMemoryUsage().getMax() / (1024 * 1024);
    }

    public static double heapUsagePercent() {
        MemoryUsage heap = memoryBean.getHeapMemoryUsage();
        return (heap.getUsed() * 100.0) / heap.getMax();
    }

    /**
     * Returns total GC count across all collectors.
     * Useful to measure GC pressure during operations.
     */
    public static long getTotalGcCount() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .filter(count -> count >= 0)
                .sum();
    }

    /**
     * Returns total GC time in milliseconds.
     * High GC time = reduced application throughput (GC overhead).
     */
    public static long getTotalGcTimeMs() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(GarbageCollectorMXBean::getCollectionTime)
                .filter(time -> time >= 0)
                .sum();
    }

    /**
     * Returns GC stats per collector (Young Gen vs Old Gen).
     * G1GC: G1 Young Generation, G1 Old Generation
     * Parallel: PS Scavenge (Young), PS MarkSweep (Old)
     */
    public static Map<String, GcStats> getGcStatsByCollector() {
        Map<String, GcStats> stats = new HashMap<>();
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            stats.put(gc.getName(), new GcStats(gc.getCollectionCount(), gc.getCollectionTime()));
        }
        return stats;
    }

    /**
     * Returns memory usage per pool (Eden, Survivor, Old Gen, Metaspace).
     * Critical for understanding WHERE memory is being consumed.
     */
    public static Map<String, MemoryPoolStats> getMemoryPoolStats() {
        Map<String, MemoryPoolStats> stats = new HashMap<>();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            MemoryUsage usage = pool.getUsage();
            stats.put(pool.getName(), new MemoryPoolStats(
                    usage.getUsed() / (1024 * 1024),
                    usage.getCommitted() / (1024 * 1024),
                    usage.getMax() > 0 ? usage.getMax() / (1024 * 1024) : -1
            ));
        }
        return stats;
    }

    /**
     * Forces a Full GC - use sparingly, only for benchmarking baseline.
     * In production, NEVER call System.gc() - let JVM manage it.
     */
    public static void forceGc() {
        System.gc();
        try {
            Thread.sleep(100);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    public record GcStats(long count, long timeMs) {}
    
    public record MemoryPoolStats(long usedMB, long committedMB, long maxMB) {}
}
