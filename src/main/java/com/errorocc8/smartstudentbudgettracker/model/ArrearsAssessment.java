package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ArrearsAssessment(String installmentId,LocalDate asOfDate,ArrearsStatus status,BigDecimal overdueAmount) { }
