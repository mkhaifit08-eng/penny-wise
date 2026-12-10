package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.*;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;

class QuickAddParserTest {
    @Test void parsesApprovedMappingsAndRequestsClarificationInsteadOfGuessing(){
        var parser=new QuickAddParser(new CategoryStore(),new QuickAddKeywordMapping[]{new QuickAddKeywordMapping("lunch","STD-EXPENSE-FOOD-BEVERAGES"),new QuickAddKeywordMapping("meal","STD-EXPENSE-OTHER")},Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"),ZoneId.of("Asia/Kuala_Lumpur")));
        var expense=parser.parse("Lunch Nasi Lemak RM12.50");assertTrue(expense.ready());assertEquals(TransactionType.EXPENSE,expense.type());assertEquals("Lunch Nasi Lemak",expense.description());assertEquals("12.50",expense.amount().toPlainString());
        assertFalse(parser.parse("mystery purchase 12").ready());assertFalse(parser.parse("transfer savings 12").ready());assertFalse(parser.parse("lunch 10 12").ready());
        assertFalse(parser.parse("lunch meal 12").ready());
    }
}
