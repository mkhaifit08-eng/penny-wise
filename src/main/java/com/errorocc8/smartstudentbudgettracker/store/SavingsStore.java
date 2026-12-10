package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.SavingsMovement;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;

/** In-memory savings storage using arrays and explicit record counts. */
public final class SavingsStore {
    private SavingsTarget[] targets = new SavingsTarget[8];
    private int targetCount;
    private SavingsMovement[] movements = new SavingsMovement[16];
    private int movementCount;

    public int getTargetCount() { return targetCount; }
    public int getMovementCount() { return movementCount; }
    public SavingsTarget[] getTargets() { return Arrays.copyOf(targets, targetCount); }
    public SavingsMovement[] getMovements() { return Arrays.copyOf(movements, movementCount); }

    public SavingsTarget findTarget(String id) {
        for (int i = 0; i < targetCount; i++) if (targets[i].id().equals(id)) return targets[i];
        return null;
    }

    public void replaceAll(SavingsTarget[] targetSnapshot, SavingsMovement[] movementSnapshot) {
        if (targetSnapshot == null || movementSnapshot == null) throw new IllegalArgumentException("Savings snapshots are required.");
        SavingsTarget[] newTargets = new SavingsTarget[Math.max(8, targetSnapshot.length)];
        for (int i = 0; i < targetSnapshot.length; i++) {
            SavingsTarget target = java.util.Objects.requireNonNull(targetSnapshot[i], "Target cannot be null.");
            for (int j = 0; j < i; j++) if (newTargets[j].id().equals(target.id()))
                throw new IllegalArgumentException("Duplicate savings target ID.");
            newTargets[i] = target;
        }
        SavingsMovement[] newMovements = new SavingsMovement[Math.max(16, movementSnapshot.length)];
        for (int i = 0; i < movementSnapshot.length; i++)
            newMovements[i] = java.util.Objects.requireNonNull(movementSnapshot[i], "Movement cannot be null.");
        targets = newTargets; targetCount = targetSnapshot.length;
        movements = newMovements; movementCount = movementSnapshot.length;
    }

    public void addTarget(SavingsTarget target) {
        if (findTarget(target.id()) != null) throw new IllegalArgumentException("Savings target ID already exists.");
        if (targetCount == targets.length) targets = Arrays.copyOf(targets, targets.length * 2);
        targets[targetCount++] = target;
    }

    public void replaceTarget(SavingsTarget target) {
        for (int i = 0; i < targetCount; i++) if (targets[i].id().equals(target.id())) { targets[i] = target; return; }
        throw new IllegalArgumentException("Savings target does not exist.");
    }

    public void addMovement(SavingsMovement movement) {
        if (movementCount == movements.length) movements = Arrays.copyOf(movements, movements.length * 2);
        movements[movementCount++] = movement;
    }
}
