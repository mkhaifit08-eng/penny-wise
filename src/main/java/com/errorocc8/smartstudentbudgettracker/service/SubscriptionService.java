package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.Subscription;
import com.errorocc8.smartstudentbudgettracker.model.SubscriptionReminder;
import com.errorocc8.smartstudentbudgettracker.model.SubscriptionStatus;
import com.errorocc8.smartstudentbudgettracker.store.SubscriptionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SubscriptionStore;

/** User-managed subscription records and informational reminders. */
public final class SubscriptionService {
    private final SubscriptionStore store;
    private final SubscriptionFileStore file;
    private final Supplier<String> ids;
    private boolean ready;

    public SubscriptionService(SubscriptionStore store, SubscriptionFileStore file, Supplier<String> ids) {
        this.store = Objects.requireNonNull(store);
        this.file = Objects.requireNonNull(file);
        this.ids = Objects.requireNonNull(ids);
    }
    public void initializeEmpty(boolean confirmed) throws IOException {
        if (!confirmed) throw new IllegalStateException("Creating subscription data requires confirmation.");
        if (file.exists()) throw new IllegalStateException("Subscription file exists; load it instead.");
        store.replaceAll(new Subscription[0]); file.save(store.getAll()); ready = true;
    }
    public void loadExisting() throws IOException { store.replaceAll(file.load()); ready = true; }
    public Subscription[] getAll() { requireReady(); return store.getAll(); }
    public Subscription create(String name, BigDecimal amount, String frequency, LocalDate renewal,
            SubscriptionStatus status, String notes, LocalDate trialEnd, boolean autoRenewConfirmed,
            LocalDate lastConfirmed) throws IOException {
        requireReady();
        Subscription sub = new Subscription(Objects.requireNonNull(ids.get()), name, amount, frequency,
                renewal, status, notes, trialEnd, autoRenewConfirmed, lastConfirmed);
        Subscription[] before = store.getAll(); store.add(sub); saveOrRollback(before); return sub;
    }
    public boolean update(Subscription replacement) throws IOException {
        requireReady(); Objects.requireNonNull(replacement);
        if (store.find(replacement.id()) == null) return false;
        Subscription[] before = store.getAll(); store.replace(replacement.id(), replacement); saveOrRollback(before); return true;
    }
    public SubscriptionReminder[] reminders(LocalDate today, int leadDays) {
        requireReady();
        if (today == null || leadDays < 0) throw new IllegalArgumentException("Reminder date and nonnegative lead time are required.");
        Subscription[] all = store.getAll(); SubscriptionReminder[] result = new SubscriptionReminder[all.length * 2];
        LocalDate through = today.plusDays(leadDays); int count = 0;
        for (Subscription sub : all) {
            if (sub.status() != SubscriptionStatus.ACTIVE) continue;
            if (!sub.nextRenewalDate().isBefore(today) && !sub.nextRenewalDate().isAfter(through))
                result[count++] = new SubscriptionReminder(sub.id(), sub.name(), SubscriptionReminder.Kind.RENEWAL,
                        sub.nextRenewalDate(), sub.trialAutoRenewConfirmed());
            if (sub.trialEndDate() != null && !sub.trialEndDate().isBefore(today) && !sub.trialEndDate().isAfter(through))
                result[count++] = new SubscriptionReminder(sub.id(), sub.name(), SubscriptionReminder.Kind.TRIAL_END,
                        sub.trialEndDate(), sub.trialAutoRenewConfirmed());
        }
        return java.util.Arrays.copyOf(result, count);
    }
    private void saveOrRollback(Subscription[] before) throws IOException {
        try { file.save(store.getAll()); }
        catch (IOException | RuntimeException ex) { store.replaceAll(before); if (ex instanceof IOException io) throw io; throw ex; }
    }
    private void requireReady() { if (!ready) throw new IllegalStateException("Load subscriptions or confirm an empty file first."); }
}
