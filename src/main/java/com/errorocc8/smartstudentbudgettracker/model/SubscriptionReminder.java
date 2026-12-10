package com.errorocc8.smartstudentbudgettracker.model;
import java.time.LocalDate;
public record SubscriptionReminder(String subscriptionId,String name,Kind kind,LocalDate date,boolean autoRenewConfirmed){public enum Kind{RENEWAL,TRIAL_END}}
