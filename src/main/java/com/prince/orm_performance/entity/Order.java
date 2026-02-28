package com.prince.orm_performance.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Order Entity - Parent in the 1:N relationship
 * 
 * KEY INTERVIEW POINTS:
 * 1. FetchType.LAZY is intentional - demonstrates N+1 problem when items are accessed
 * 2. Each Order has ~25 OrderItems, creating large object graphs
 * 3. When 40K orders are loaded, we get 40K + (40K * 25) = 1M+ objects in heap
 * 4. These objects fill Eden space rapidly, causing frequent Minor GC
 * 5. Long-running transactions cause objects to survive multiple GC cycles
 * 6. Objects surviving GC get promoted to Old Generation (premature promotion)
 * 7. Eventually leads to Full GC and potential GC thrashing
 */
@Entity
@Table(name = "orders", indexes = {
    @Index(name = "idx_orders_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_name")
    private String customerName;

    @Column(length = 50)
    private String status;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /**
     * LAZY fetch demonstrates:
     * - N+1 Query Problem: Accessing items triggers separate SELECT for EACH order
     * - Persistence Context bloat: All loaded entities stay in memory until session ends
     * - Object graph explosion: Each access expands the in-memory object graph
     * 
     * PRODUCTION FIX: Use JOIN FETCH or EntityGraph, process in batches with clear()
     */
    @OneToMany(mappedBy = "order", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        if (this.status == null) {
            this.status = "NEW";
        }
    }
}