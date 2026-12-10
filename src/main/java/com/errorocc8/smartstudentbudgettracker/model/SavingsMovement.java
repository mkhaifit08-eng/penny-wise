package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** A persisted internal transfer between savings buckets. A null source means Unallocated Savings. */
public record SavingsMovement(LocalDate date, SavingsMovementType type, String sourceTargetId,
        String destinationTargetId, BigDecimal amount) {
    public SavingsMovement {
        Objects.requireNonNull(date, "Movement date is required.");
        Objects.requireNonNull(type, "Movement type is required.");
        if (type == SavingsMovementType.TARGET_TO_UNALLOCATED) {
            if (destinationTargetId != null) throw new IllegalArgumentException("Unallocated transfers cannot have a target destination.");
        } else if (destinationTargetId == null || destinationTargetId.isBlank())
            throw new IllegalArgumentException("Destination target ID is required.");
        if (type == SavingsMovementType.UNALLOCATED_TO_TARGET && sourceTargetId != null)
            throw new IllegalArgumentException("Unallocated transfers cannot have a target source.");
        if (type == SavingsMovementType.TARGET_TO_TARGET
                && (sourceTargetId == null || sourceTargetId.isBlank()))
            throw new IllegalArgumentException("Source target ID is required.");
        if (type == SavingsMovementType.TARGET_TO_UNALLOCATED
                && (sourceTargetId == null || sourceTargetId.isBlank()))
            throw new IllegalArgumentException("Source target ID is required.");
        if (sourceTargetId != null && sourceTargetId.equals(destinationTargetId))
            throw new IllegalArgumentException("Source and destination targets must differ.");
        amount = Objects.requireNonNull(amount, "Movement amount is required.").setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() <= 0) throw new IllegalArgumentException("Movement amount must be positive.");
    }
}
