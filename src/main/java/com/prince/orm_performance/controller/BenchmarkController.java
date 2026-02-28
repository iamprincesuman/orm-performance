package com.prince.orm_performance.controller;

import com.prince.orm_performance.benchmark.BenchmarkService;
import com.prince.orm_performance.benchmark.ExecutionMetrics;
import com.prince.orm_performance.reprocessing.*;
import com.prince.orm_performance.repository.OrderRepository;
import com.prince.orm_performance.util.JvmMemoryUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Benchmark Controller - REST endpoints to run and compare different strategies
 * 
 * INTERVIEW DEMO FLOW:
 * 1. GET /benchmark/status - Check data count and JVM state
 * 2. GET /benchmark/reset - Reset orders to NEW status
 * 3. GET /benchmark/naive - Run N+1 query approach (WATCH JCONSOLE!)
 * 4. GET /benchmark/reset - Reset orders
 * 5. GET /benchmark/batched - Run batched approach (COMPARE IN JCONSOLE!)
 * 6. GET /benchmark/compare - Run all strategies and see comparison
 */
@Slf4j
@RestController
@RequestMapping("/benchmark")
@RequiredArgsConstructor
public class BenchmarkController {

    private final NaiveStrategy naive;
    private final BatchedStrategy batched;
    private final JoinFetchStrategy joinFetch;
    private final OptimizedBatchStrategy optimized;
    private final BenchmarkService benchmarkService;
    private final OrderRepository orderRepository;

    /**
     * Returns current system status - useful before running benchmarks
     */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("totalOrders", orderRepository.count());
        status.put("newOrders", orderRepository.countByStatus("NEW"));
        status.put("processedOrders", orderRepository.countByStatus("PROCESSED"));
        status.put("heapUsedMB", JvmMemoryUtil.heapUsedMB());
        status.put("heapMaxMB", JvmMemoryUtil.heapMaxMB());
        status.put("heapUsagePercent", String.format("%.1f%%", JvmMemoryUtil.heapUsagePercent()));
        status.put("totalGcCount", JvmMemoryUtil.getTotalGcCount());
        status.put("totalGcTimeMs", JvmMemoryUtil.getTotalGcTimeMs());
        return status;
    }

    /**
     * Resets all orders to NEW status for re-running benchmarks
     */
    @PostMapping("/reset")
    @Transactional
    public Map<String, Object> reset() {
        log.info("Resetting all orders to NEW status...");
        int updated = orderRepository.resetAllOrdersStatus();
        
        // Force GC to establish clean baseline
        JvmMemoryUtil.forceGc();
        
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Reset complete");
        result.put("ordersReset", updated);
        result.put("heapUsedMB", JvmMemoryUtil.heapUsedMB());
        return result;
    }

    /**
     * NAIVE STRATEGY - Demonstrates N+1 problem and memory bloat
     * WATCH JCONSOLE: See Eden fill rapidly, frequent GC, memory spike
     */
    @GetMapping("/naive")
    public ExecutionMetrics runNaive(@RequestParam(defaultValue = "false") boolean forceGc) {
        log.warn("⚠️ Running NAIVE strategy - expect high memory usage and many GCs");
        return benchmarkService.run(naive, forceGc);
    }

    /**
     * BATCHED STRATEGY - Demonstrates memory-bounded processing
     * WATCH JCONSOLE: See flat memory profile, controlled GC
     */
    @GetMapping("/batched")
    public ExecutionMetrics runBatched(@RequestParam(defaultValue = "false") boolean forceGc) {
        log.info("Running BATCHED strategy with flush+clear");
        return benchmarkService.run(batched, forceGc);
    }

    /**
     * JOIN FETCH STRATEGY - Eliminates N+1 but loads everything at once
     * WATCH JCONSOLE: Initial memory spike, then stable
     */
    @GetMapping("/join-fetch")
    public ExecutionMetrics runJoinFetch(@RequestParam(defaultValue = "false") boolean forceGc) {
        log.info("Running JOIN FETCH strategy - single query");
        return benchmarkService.run(joinFetch, forceGc);
    }

    /**
     * OPTIMIZED STRATEGY - Production-ready solution
     * WATCH JCONSOLE: Flat memory, minimal GC, fast execution
     */
    @GetMapping("/optimized")
    public ExecutionMetrics runOptimized(@RequestParam(defaultValue = "false") boolean forceGc) {
        log.info("Running OPTIMIZED strategy - batched with IN clause");
        return benchmarkService.run(optimized, forceGc);
    }

    /**
     * COMPARISON - Runs batched and optimized strategies for comparison
     * NOTE: Skips naive and join-fetch in comparison as they may cause OOM with large data
     */
    @GetMapping("/compare")
    public ResponseEntity<Map<String, Object>> compare() {
        log.info("Running strategy comparison...");
        
        Map<String, Object> comparison = new LinkedHashMap<>();
        comparison.put("datasetSize", orderRepository.count());
        
        // Reset and run batched
        orderRepository.resetAllOrdersStatus();
        JvmMemoryUtil.forceGc();
        ExecutionMetrics batchedMetrics = benchmarkService.run(batched, false);
        
        // Reset and run optimized
        orderRepository.resetAllOrdersStatus();
        JvmMemoryUtil.forceGc();
        ExecutionMetrics optimizedMetrics = benchmarkService.run(optimized, false);
        
        comparison.put("batched", batchedMetrics);
        comparison.put("optimized", optimizedMetrics);
        
        // Calculate improvements
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("queryReduction", String.format("%.1fx fewer queries", 
                (double) batchedMetrics.getEstimatedQueryCount() / optimizedMetrics.getEstimatedQueryCount()));
        summary.put("timeComparison", String.format("Batched: %dms, Optimized: %dms",
                batchedMetrics.getExecutionTimeMs(), optimizedMetrics.getExecutionTimeMs()));
        summary.put("memoryComparison", String.format("Batched delta: %dMB, Optimized delta: %dMB",
                batchedMetrics.getMemoryDeltaMB(), optimizedMetrics.getMemoryDeltaMB()));
        
        comparison.put("summary", summary);
        comparison.put("recommendation", "Use OPTIMIZED strategy for production - best balance of performance and memory");
        
        return ResponseEntity.ok(comparison);
    }

    /**
     * Force garbage collection (for testing only)
     */
    @PostMapping("/force-gc")
    public Map<String, Object> forceGc() {
        long before = JvmMemoryUtil.heapUsedMB();
        JvmMemoryUtil.forceGc();
        long after = JvmMemoryUtil.heapUsedMB();
        
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("heapBeforeMB", before);
        result.put("heapAfterMB", after);
        result.put("freedMB", before - after);
        return result;
    }
}