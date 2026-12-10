package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.time.LocalDateTime;

/**
 * One calendar-month budget period (Spec §8.2, BR-09). yearMonth uses the
 * ISO YYYY-MM key. totalAllocated is derived and never persisted.
 */
public class BudgetPeriod {

    public enum Status { DRAFT, ACTIVE, CLOSED }

    private final String id;
    private final String yearMonth; // YYYY-MM
    private Status status;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime closedAt;

    public BudgetPeriod(String id, String yearMonth, Status status, LocalDateTime createdAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Period id cannot be blank.");
        }
        if (yearMonth == null || !yearMonth.matches("\\d{4}-\\d{2}")) {
            throw new IllegalArgumentException("Year-month must use the ISO YYYY-MM format.");
        }
        int month = Integer.parseInt(yearMonth.substring(5, 7));
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("Month must be between 01 and 12.");
        }
        this.id = id;
        this.yearMonth = yearMonth;
        this.status = status == null ? Status.DRAFT : status;
        this.createdAt = createdAt == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : createdAt;
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public String getYearMonth() {
        return yearMonth;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status newStatus) {
        if (newStatus == null) {
            throw new IllegalArgumentException("Status cannot be null.");
        }
        // Allowed transitions: DRAFT -> ACTIVE -> CLOSED
        boolean valid = (status == Status.DRAFT && newStatus == Status.ACTIVE)
                || (status == Status.ACTIVE && newStatus == Status.CLOSED);
        if (!valid) {
            throw new IllegalStateException("Invalid period status transition " + status + " -> " + newStatus);
        }
        this.status = newStatus;
        if (newStatus == Status.CLOSED) {
            this.closedAt = LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur"));
        }
        this.updatedAt = LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur"));
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }
}
