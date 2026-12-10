package com.errorocc8.smartstudentbudgettracker.model;
import java.math.BigDecimal;import java.math.RoundingMode;import java.util.Objects;
public record AdjustmentEntry(AdjustmentBucket bucket,String bucketId,BigDecimal delta){
 public AdjustmentEntry{Objects.requireNonNull(bucket);delta=Objects.requireNonNull(delta).setScale(2,RoundingMode.HALF_UP);if(delta.signum()==0)throw new IllegalArgumentException("Adjustment must be nonzero.");if((bucket==AdjustmentBucket.CUSTOM_TARGET)!=(bucketId!=null&&!bucketId.isBlank()))throw new IllegalArgumentException("Only custom targets require a bucket ID.");}
}
