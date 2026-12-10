package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One triggered budget alert (Spec §15). Alerts apply to Child Categories
 * only (BR-23); an alert is not a transaction record (BR-28 boundary).
 */
public class BudgetAlert {

    public enum Status { NEW, ACKNOWLEDGED }

    private final String id;
    private final String budgetPeriodId;
    private final String categoryId;
    private final BigDecimal thresholdPercent; // crossed threshold, e.g. 90.00
    private final LocalDateTime triggeredAt;
    private Status status;
    private String message;

    public BudgetAlert(String id, String budgetPeriodId, String categoryId,
                       BigDecimal thresholdPercent, LocalDateTime triggeredAt, String message) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Alert id cannot be blank.");
        }
        this.id = id;
        this.budgetPeriodId = budgetPeriodId;
        this.categoryId = categoryId;
        this.thresholdPercent = thresholdPercent.setScale(2, java.math.RoundingMode.HALF_UP);
        this.triggeredAt = triggeredAt == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : triggeredAt;
        this.status = Status.NEW;
        this.message = message;
    }

    public String getId() {
        return id;
    }

    public String getBudgetPeriodId() {
        return budgetPeriodId;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public BigDecimal getThresholdPercent() {
        return thresholdPercent;
    }

    public LocalDateTime getTriggeredAt() {
        return triggeredAt;
    }

    public Status getStatus() {
        return status;
    }

    public void acknowledge() {
        this.status = Status.ACKNOWLEDGED;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
