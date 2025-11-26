package com.sungrow.inventory.enums;

public enum OrderStatus {
    CREATED,
    PAID,
    SHIPPED,
    COMPLETED,
    CANCELLED;

    // Enforces valid state transitions to prevent invalid order flow
    // CREATED -> PAID -> SHIPPED -> COMPLETED (happy path)
    // CREATED/PAID can be cancelled, but SHIPPED/COMPLETED cannot
    public boolean canTransitionTo(OrderStatus newStatus) {
        return switch (this) {
            case CREATED -> newStatus == PAID || newStatus == CANCELLED;
            case PAID -> newStatus == SHIPPED || newStatus == CANCELLED;
            case SHIPPED -> newStatus == COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }
}
