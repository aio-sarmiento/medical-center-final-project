package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidPaymentRuleException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pays a percentage of the case's actual cost, e.g. 60% of €180 = €108.00. */
public class PercentageRule implements PaymentRule {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final BigDecimal percent;

    public PercentageRule(int percent) {
        this(BigDecimal.valueOf(percent));
    }

    public PercentageRule(BigDecimal percent) {
        if (percent == null || percent.signum() < 0 || percent.compareTo(HUNDRED) > 0) {
            throw new InvalidPaymentRuleException("Payment rate must be between 0% and 100%, got " + percent + "%.");
        }
        this.percent = percent;
    }

    @Override
    public BigDecimal apply(BigDecimal eligibleAmount) {
        return eligibleAmount.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    @Override
    public String describe() {
        return percent.stripTrailingZeros().toPlainString() + "% of actual cost";
    }
}
