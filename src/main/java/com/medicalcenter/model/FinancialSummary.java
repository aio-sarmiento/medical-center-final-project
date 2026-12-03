package com.medicalcenter.model;

import java.math.BigDecimal;

/**
 * A patient's money picture (Appendix E). Budget, charges and payments are three different numbers:
 * remaining budget = budget - actual costs; outstanding balance = actual costs - payments.
 */
public record FinancialSummary(String patientId, BigDecimal budget, BigDecimal totalEstimated,
                               BigDecimal totalActual, BigDecimal remainingBudget,
                               BigDecimal totalPaid, BigDecimal outstanding) {

    public boolean isOverBudget() {
        return remainingBudget.signum() < 0;
    }

    public boolean isEstimateOverBudget() {
        return totalEstimated.compareTo(budget) > 0;
    }
}
