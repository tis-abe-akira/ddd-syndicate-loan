package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * ドローダウンの条件。業務ルール(UC-016 step 8)を満たしたものだけを作る。
 *
 * @param amount             引き出す額(円)
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param annualInterestRate 年利(%)
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法
 */
public record DrawdownTerms(
        BigDecimal amount,
        String purpose,
        LocalDate drawdownDate,
        BigDecimal annualInterestRate,
        int termMonths,
        RepaymentMethod repaymentMethod) {

    /** 額の上限(エンティティモデル)。 */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999");
    /** 使途の長さの上限(エンティティモデル)。 */
    public static final int MAX_PURPOSE_LENGTH = 500;
    /** 年利の小数の桁数の上限(エンティティモデル)。 */
    public static final int MAX_RATE_SCALE = 6;

    public DrawdownTerms {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(drawdownDate, "drawdownDate");
        Objects.requireNonNull(annualInterestRate, "annualInterestRate");
        Objects.requireNonNull(repaymentMethod, "repaymentMethod");
        // UC-016 BR-003: The amount drawn is at least one yen (and a whole yen).
        if (amount.compareTo(BigDecimal.ONE) < 0 || amount.compareTo(MAX_AMOUNT) > 0
                || amount.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Invalid amount: " + amount);
        }
        if (purpose.isBlank() || purpose.length() > MAX_PURPOSE_LENGTH) {
            throw new IllegalArgumentException("Invalid purpose");
        }
        // UC-016 BR-008: The term is 1 to 600 months, the rate 0% to 100%.
        if (termMonths < 1 || termMonths > 600) {
            throw new IllegalArgumentException("Invalid term: " + termMonths);
        }
        if (annualInterestRate.signum() < 0 || annualInterestRate.compareTo(BigDecimal.valueOf(100)) > 0
                || annualInterestRate.stripTrailingZeros().scale() > MAX_RATE_SCALE) {
            throw new IllegalArgumentException("Invalid rate: " + annualInterestRate);
        }
        amount = amount.setScale(0);
    }

    // UC-016 BR-008: Repayment is monthly.
    public RepaymentCycle repaymentCycle() {
        return RepaymentCycle.MONTHLY;
    }
}
