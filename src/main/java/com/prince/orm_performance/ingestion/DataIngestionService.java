package com.prince.orm_performance.ingestion;

import com.prince.orm_performance.entity.Order;
import com.prince.orm_performance.entity.OrderItem;
import com.prince.orm_performance.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Data Ingestion Service - Generates test dataset
 * 
 * DATASET DESIGN (Interview talking point):
 * - 10,000 orders with 25 items each = 250,000 OrderItem records
 * - Total: 260,000 entities to stress test JVM memory
 * - Each Order object: ~100 bytes + references
 * - Each OrderItem: ~80 bytes
 * - Full graph in memory: ~50-100MB+ (depends on JVM overhead)
 * 
 * WHY THIS MATTERS:
 * - Large dataset amplifies N+1 problem (10K extra queries!)
 * - Many objects = high allocation rate = Eden fills fast
 * - Long-lived objects (during processing) = promotion pressure
 * - Perfect for demonstrating GC behavior in JConsole
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataIngestionService implements CommandLineRunner {

    private final OrderRepository orderRepository;
    private final EntityManager entityManager;

    @Value("${app.data.order-count:10000}")
    private int orderCount;

    @Value("${app.data.items-per-order:25}")
    private int itemsPerOrder;

    @Override
    @Transactional
    public void run(String... args) {
        long existingCount = orderRepository.count();
        
        if (existingCount > 0) {
            log.info("Database already has {} orders. Skipping data generation.", existingCount);
            log.info("To regenerate: DROP tables and restart, or clear via API");
            return;
        }

        log.info("╔════════════════════════════════════════════════════════════╗");
        log.info("║  GENERATING TEST DATA                                      ║");
        log.info("║  Orders: {}                                            ║", String.format("%,d", orderCount));
        log.info("║  Items per order: {}                                      ║", itemsPerOrder);
        log.info("║  Total OrderItems: {}                                ║", String.format("%,d", orderCount * itemsPerOrder));
        log.info("╚════════════════════════════════════════════════════════════╝");

        long startTime = System.currentTimeMillis();
        int batchSize = 500;

        for (int i = 0; i < orderCount; i++) {
            Order order = Order.builder()
                    .customerName("Customer_" + i)
                    .status("NEW")
                    .build();

            for (int j = 0; j < itemsPerOrder; j++) {
                OrderItem item = OrderItem.builder()
                        .productName("Product_" + j)
                        .price(Math.random() * 1000)
                        .quantity((int) (Math.random() * 5) + 1)
                        .order(order)
                        .build();
                order.getItems().add(item);
            }

            entityManager.persist(order);

            // Batch flush for efficient insertion
            if (i > 0 && i % batchSize == 0) {
                entityManager.flush();
                entityManager.clear();
                
                if (i % 2000 == 0) {
                    log.info("Progress: {}/{} orders created...", i, orderCount);
                }
            }
        }

        entityManager.flush();
        entityManager.clear();

        long duration = System.currentTimeMillis() - startTime;
        log.info("✓ Data generation complete: {} orders, {} items in {} ms",
                orderCount, orderCount * itemsPerOrder, duration);
    }
}