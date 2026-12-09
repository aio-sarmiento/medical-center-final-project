package com.medicalcenter.service;

import java.math.BigDecimal;

/**
 * How a specialist is paid for one eligible case (Strategy pattern).
 * PaymentService only knows this interface, so a new rule is a new class, not an edit to the service.
 */
public interface PaymentRule {

    BigDecimal apply(BigDecimal eligibleAmount);

    String describe();
}
