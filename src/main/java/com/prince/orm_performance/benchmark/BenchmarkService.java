package com.prince.orm_performance.benchmark;

import com.prince.orm_performance.reprocessing.ReprocessingStrategy;
import com.prince.orm_performance.util.JvmMemoryUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Benchmark Service - Executes strategies and captures comprehensive JVM metrics.
 * 
 * INTERVIEW TALKING POINTS:
 * 1. Captures before/after snapshots to measure delta (impact of operation)
 * 2. GC metrics reveal allocation pressure and memory efficiency
 * 3. Per-collector stats show if Young GC or Old GC is triggered
 * 4. High Old GC count indicates premature promotion or memory leak
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BenchmarkService {

    /**
     * Runs a strategy and captures comprehensive metrics.
     * Call forceGc before to establish baseline (optional, controlled via param).
     */
    public ExecutionMetrics run(ReprocessingStrategy strategy) {
        return run(strategy, false);
    }

    public ExecutionMetrics run(ReprocessingStrategy strategy, boolean forceGcBefore) {
        
        if (forceGcBefore) {
            log.info("Forcing GC to establish baseline...");
            JvmMemoryUtil.forceGc();
        }

        // Capture BEFORE metrics
        long memBefore = JvmMemoryUtil.heapUsedMB();
        long gcCountBefore = JvmMemoryUtil.getTotalGcCount();
        long gcTimeBefore = JvmMemoryUtil.getTotalGcTimeMs();
        Map<String, JvmMemoryUtil.GcStats> gcStatsBefore = JvmMemoryUtil.getGcStatsByCollector();
        
        long peakHeap = memBefore;
        long startTime = System.currentTimeMillis();

        // Execute the strategy
        int recordsProcessed = strategy.execute();

        long endTime = System.currentTimeMillis();
        
        // Capture AFTER metrics
        long memAfter = JvmMemoryUtil.heapUsedMB();
        long gcCountAfter = JvmMemoryUtil.getTotalGcCount();
        long gcTimeAfter = JvmMemoryUtil.getTotalGcTimeMs();
        Map<String, JvmMemoryUtil.GcStats> gcStatsAfter = JvmMemoryUtil.getGcStatsByCollector();
        double heapUsagePercent = JvmMemoryUtil.heapUsagePercent();
        
        // Peak heap tracking (approximate - actual peak would need sampling thread)
        peakHeap = Math.max(peakHeap, memAfter);

        // Calculate per-collector deltas
        Map<String, ExecutionMetrics.GcCollectorMetrics> collectorMetrics = new HashMap<>();
        for (String collector : gcStatsAfter.keySet()) {
            JvmMemoryUtil.GcStats before = gcStatsBefore.getOrDefault(collector, new JvmMemoryUtil.GcStats(0, 0));
            JvmMemoryUtil.GcStats after = gcStatsAfter.get(collector);
            
            collectorMetrics.put(collector, ExecutionMetrics.GcCollectorMetrics.builder()
                    .collectorName(collector)
                    .countBefore(before.count())
                    .countAfter(after.count())
                    .countDelta(after.count() - before.count())
                    .timeBefore(before.timeMs())
                    .timeAfter(after.timeMs())
                    .timeDeltaMs(after.timeMs() - before.timeMs())
                    .build());
        }

        long executionTime = endTime - startTime;
        long gcTimeDelta = gcTimeAfter - gcTimeBefore;
        double gcOverhead = executionTime > 0 ? (gcTimeDelta * 100.0) / executionTime : 0;
        double throughput = executionTime > 0 ? (recordsProcessed * 1000.0) / executionTime : 0;

        ExecutionMetrics metrics = ExecutionMetrics.builder()
                .strategy(strategy.name())
                .description(strategy.description())
                .executionTimeMs(executionTime)
                .memoryBeforeMB(memBefore)
                .memoryAfterMB(memAfter)
                .memoryDeltaMB(memAfter - memBefore)
                .peakHeapUsageMB(peakHeap)
                .heapUsagePercent(heapUsagePercent)
                .gcCountBefore(gcCountBefore)
                .gcCountAfter(gcCountAfter)
                .gcCountDelta(gcCountAfter - gcCountBefore)
                .gcTimeBefore(gcTimeBefore)
                .gcTimeAfter(gcTimeAfter)
                .gcTimeDeltaMs(gcTimeDelta)
                .gcCollectorStats(collectorMetrics)
                .recordsProcessed(recordsProcessed)
                .estimatedQueryCount(strategy.estimatedQueryCount(recordsProcessed))
                .recordsPerSecond(throughput)
                .gcOverheadPercent(gcOverhead)
                .build();

        logMetrics(metrics);
        return metrics;
    }

    private void logMetrics(ExecutionMetrics m) {
        log.info("\n" + """
            ╔══════════════════════════════════════════════════════════════════╗
            ║  BENCHMARK RESULTS: {}
            ╠══════════════════════════════════════════════════════════════════╣
            ║  Description: {}
            ╠══════════════════════════════════════════════════════════════════╣
            ║  TIMING
            ║    Execution Time: {} ms
            ║    Records Processed: {}
            ║    Throughput: {:.2f} records/sec
            ╠══════════════════════════════════════════════════════════════════╣
            ║  MEMORY (Heap)
            ║    Before: {} MB
            ║    After: {} MB
            ║    Delta: {} MB
            ║    Heap Usage: {:.1f}%%
            ╠══════════════════════════════════════════════════════════════════╣
            ║  GARBAGE COLLECTION
            ║    GC Count Delta: {} collections
            ║    GC Time Delta: {} ms
            ║    GC Overhead: {:.2f}%%
            ║    Estimated Queries: {}
            ╚══════════════════════════════════════════════════════════════════╝
            """,
                m.getStrategy(),
                m.getDescription(),
                m.getExecutionTimeMs(),
                m.getRecordsProcessed(),
                m.getRecordsPerSecond(),
                m.getMemoryBeforeMB(),
                m.getMemoryAfterMB(),
                m.getMemoryDeltaMB(),
                m.getHeapUsagePercent(),
                m.getGcCountDelta(),
                m.getGcTimeDeltaMs(),
                m.getGcOverheadPercent(),
                m.getEstimatedQueryCount()
        );

        // Log per-collector stats
        if (m.getGcCollectorStats() != null) {
            m.getGcCollectorStats().forEach((name, stats) -> {
                if (stats.getCountDelta() > 0) {
                    log.info("  GC Collector [{}]: {} collections, {} ms", 
                            name, stats.getCountDelta(), stats.getTimeDeltaMs());
                }
            });
        }
    }
}