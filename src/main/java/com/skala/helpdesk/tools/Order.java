package com.skala.helpdesk.tools;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "customer_orders")
public class Order {

    @Id
    private String id;
    private String userId;
    private String itemName;
    private String status;
    private LocalDate estimatedArrival;
    private LocalDate deliveredAt;

    protected Order() {}

    public Order(String id, String userId, String itemName, String status,
                 LocalDate estimatedArrival, LocalDate deliveredAt) {
        this.id = id;
        this.userId = userId;
        this.itemName = itemName;
        this.status = status;
        this.estimatedArrival = estimatedArrival;
        this.deliveredAt = deliveredAt;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getItemName() { return itemName; }
    public String getStatus() { return status; }
    public LocalDate getEstimatedArrival() { return estimatedArrival; }
    public LocalDate getDeliveredAt() { return deliveredAt; }
}
