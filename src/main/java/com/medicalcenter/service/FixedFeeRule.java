package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidPaymentRuleException;
import com.medicalcenter.util.Money;

import java.math.BigDecimal;

/** Pays the same fixed amount for every eligible case, whatever it cost. */
public class FixedFeeRule implements PaymentRule {

    private final BigDecimal fee;

    public FixedFeeRule(BigDecimal fee) {
        if (fee == null || fee.signum() < 0) {
            throw new InvalidPaymentRuleException("A fixed fee cannot be negative, got " + fee + ".");
        }
        this.fee = Money.cents(fee);
    }

    @Override
    public BigDecimal apply(BigDecimal eligibleAmount) {
        return fee;
    }

    @Override
    public String describe() {
        return "fixed fee of " + Money.format(fee) + " per case";
    }
}
