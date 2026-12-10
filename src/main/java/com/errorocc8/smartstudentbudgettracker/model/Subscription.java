package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** User-maintained subscription details; renewals are reminders, never transactions. */
public record Subscription(String id,String name,BigDecimal expectedAmount,String frequency,
        LocalDate nextRenewalDate,SubscriptionStatus status,String notes,LocalDate trialEndDate,
        boolean trialAutoRenewConfirmed,LocalDate lastConfirmedDate) {
    public Subscription {
        if(id==null||id.isBlank()||name==null||name.isBlank())throw new IllegalArgumentException("Subscription ID and name are required.");name=name.trim();
        expectedAmount=Objects.requireNonNull(expectedAmount).setScale(2,RoundingMode.HALF_UP);if(expectedAmount.signum()<=0)throw new IllegalArgumentException("Expected amount must be positive.");
        if(frequency==null||frequency.isBlank())throw new IllegalArgumentException("Billing frequency is required.");frequency=frequency.trim();
        Objects.requireNonNull(nextRenewalDate);Objects.requireNonNull(status);
        if(trialAutoRenewConfirmed&&trialEndDate==null)throw new IllegalArgumentException("Trial auto-renew confirmation requires a trial end date.");
    }
}
