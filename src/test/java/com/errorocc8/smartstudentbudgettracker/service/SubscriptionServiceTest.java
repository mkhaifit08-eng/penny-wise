package com.errorocc8.smartstudentbudgettracker.service;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;import java.nio.file.Path;import java.time.LocalDate;import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;
class SubscriptionServiceTest {
    @TempDir Path directory;
    @Test void persistsSubscriptionsAndRemindsOnlyForActiveRecords()throws Exception{
        LocalDate today=LocalDate.of(2026,12,3);var file=new SubscriptionFileStore(directory.resolve("subscriptions.txt"));var ids=new java.util.concurrent.atomic.AtomicInteger();var service=new SubscriptionService(new SubscriptionStore(),file,()->"SUB-"+ids.incrementAndGet());service.initializeEmpty(true);
        service.create("Music provider",new BigDecimal("9.99"),"Monthly",today.plusDays(3),SubscriptionStatus.ACTIVE,null,today.plusDays(2),false,today);
        service.create("Cancelled app",new BigDecimal("5"),"Monthly",today.plusDays(1),SubscriptionStatus.CANCELLED,null,null,false,today);
        var restored=new SubscriptionService(new SubscriptionStore(),file,()->"unused");restored.loadExisting();
        assertEquals(2,restored.reminders(today,5).length);assertEquals(SubscriptionReminder.Kind.RENEWAL,restored.reminders(today,5)[0].kind());
        assertFalse(restored.reminders(today,1).length>0);assertEquals(2,file.load().length);
    }
}
