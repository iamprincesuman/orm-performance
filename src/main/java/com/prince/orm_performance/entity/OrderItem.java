package com.prince.orm_performance.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * OrderItem Entity - Child in the 1:N relationship
 * 
 * KEY INTERVIEW POINTS:
 * 1. Each Order has 25 items -> 40K orders = 1M OrderItem objects
 * 2. Each object consumes heap memory (~40-80 bytes overhead + field data)
 * 3. When accessed via LAZY loading, triggers individual SELECT queries (N+1)
 * 4. All items stay in Persistence Context until transaction ends or clear()
 * 5. Large collections cause "object graph explosion" in memory
 */
@Entity
@Table(name = "order_items", indexes = {
    @Index(name = "idx_order_items_order_id", columnList = "order_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_name")
    private String productName;

    private double price;

    @Builder.Default
    private Integer quantity = 1;

    /**
     * LAZY fetch on ManyToOne prevents unnecessary joins when only item data is needed
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;
}