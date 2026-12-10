package com.errorocc8.smartstudentbudgettracker.model;

import java.util.Objects;

/** One backend-paginated Account Book result. totalEntries counts transaction and adjustment rows. */
public record AccountBookPage(AccountBookEntry[] entries, int pageNumber, int totalPages, int totalEntries) {
    public AccountBookPage { entries = Objects.requireNonNull(entries).clone(); }
    @Override public AccountBookEntry[] entries() { return entries.clone(); }
}
