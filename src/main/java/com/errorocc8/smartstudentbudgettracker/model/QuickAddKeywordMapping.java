package com.errorocc8.smartstudentbudgettracker.model;

public record QuickAddKeywordMapping(String keyword,String categoryId) {
    public QuickAddKeywordMapping { if(keyword==null||keyword.isBlank()||categoryId==null||categoryId.isBlank())throw new IllegalArgumentException("Keyword and category are required.");keyword=keyword.trim().toLowerCase(java.util.Locale.ROOT); }
}
