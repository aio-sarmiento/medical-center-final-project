package com.medicalcenter.model;

import java.math.BigDecimal;

/** One row of the specialist payment worksheet (Appendix F). */
public record PaymentLine(String caseId, String specialistName, BigDecimal eligibleAmount,
                          String rule, BigDecimal payment) {
}
