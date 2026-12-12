package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * ドローダウンの返済予定表(REPAYMENT_SCHEDULE_ITEM の並び)。返済日の順に、1回目から並ぶ。
 *
 * @param installments 各回の返済
 */
public record RepaymentSchedule(List<Installment> installments) {

    /** 月利 = 年利(%) ÷ 100 ÷ 12。年利の小数は6桁までなので、月利は「年利 × 10^6 ÷ この値」で正確に表せる。 */
    private static final BigInteger MONTHLY_RATE_DENOMINATOR = BigInteger.valueOf(1_200_000_000L);

    public RepaymentSchedule {
        installments = List.copyOf(installments);
        LocalDate previous = null;
        for (int i = 0; i < installments.size(); i++) {
            Installment installment = installments.get(i);
            if (installment.installmentNo() != i + 1) {
                throw new IllegalArgumentException("Installments are numbered from 1 without gaps");
            }
            if (previous != null && !installment.dueDate().isAfter(previous)) {
                throw new IllegalArgumentException("Due dates follow the order of the installments");
            }
            previous = installment.dueDate();
        }
    }

    /**
     * UC-018 step 6: ドローダウンの返済方法、返済期間、年利から返済予定表を作る。
     *
     * @param terms         ドローダウンの条件。返済日は実行日から数える
     * @param isBusinessDay 銀行営業日か(C-005)
     * @throws BusinessRuleException 最終回より前に元本の残りが尽き、BR-005 の決め方では予定表を作れないとき(A9)
     */
    public static RepaymentSchedule of(DrawdownTerms terms, Predicate<LocalDate> isBusinessDay) {
        // UC-018 A9 (BR-005): no schedule when the principal would run out before the last installment.
        List<Amounts> amounts = amounts(terms).orElseThrow(() -> new BusinessRuleException(
                "この返済期間と年利では、最終回より前に元本の残りがなくなるため、元利均等返済の返済予定表を作れません。"));
        List<Installment> installments = amounts.stream()
                .map(each -> new Installment(each.number(),
                        dueDate(terms.drawdownDate(), each.number(), isBusinessDay),
                        new BigDecimal(each.principal()), new BigDecimal(each.interest())))
                .toList();
        RepaymentSchedule schedule = new RepaymentSchedule(installments);
        // UC-018 BR-008: The principal of the schedule adds up to the amount drawn, to the yen.
        if (schedule.principalTotal().compareTo(terms.amount()) != 0) {
            throw new IllegalStateException("The principal does not add up to the amount drawn");
        }
        return schedule;
    }

    /**
     * UC-018 A9: ドローダウンの条件で返済予定表を作れるか。元利均等返済で、最終回より前に元本の残りがなくなる(0円に
     * なる)なら作れない(BR-005)。返済日は確かめない。
     */
    public static boolean canBeMade(DrawdownTerms terms) {
        return amounts(terms).isPresent();
    }

    /** 元本の合計。 */
    public BigDecimal principalTotal() {
        return installments.stream().map(Installment::principal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 各回の元本と利息。作れないとき(A9)は空。 */
    private static Optional<List<Amounts>> amounts(DrawdownTerms terms) {
        BigInteger principal = terms.amount().toBigIntegerExact();
        BigInteger rateNumerator = terms.annualInterestRate().setScale(6).unscaledValue();
        int count = terms.termMonths();
        return switch (terms.repaymentMethod()) {
            case EQUAL_INSTALLMENT -> equalInstallments(principal, rateNumerator, count);
            case BULLET_PAYMENT -> Optional.of(bulletPayment(principal, rateNumerator, count));
        };
    }

    // UC-018 BR-005: A constant payment rounded up; interest on the balance rounded down; the last
    // installment takes the remaining principal.
    private static Optional<List<Amounts>> equalInstallments(BigInteger principal, BigInteger rateNumerator, int count) {
        BigInteger payment = equalPayment(principal, rateNumerator, count);
        List<Amounts> amounts = new ArrayList<>();
        BigInteger remaining = principal;
        for (int number = 1; number <= count; number++) {
            BigInteger interest = monthlyInterest(remaining, rateNumerator);
            BigInteger repaid = number == count ? remaining : payment.subtract(interest);
            // UC-018 BR-005 (A9): the principal runs out (reaches 0) before the last installment.
            if (number < count && repaid.compareTo(remaining) >= 0) {
                return Optional.empty();
            }
            amounts.add(new Amounts(number, repaid, interest));
            remaining = remaining.subtract(repaid);
        }
        return Optional.of(amounts);
    }

    /**
     * UC-018 BR-005: 毎回の支払額。元本 × 月利 × (1 + 月利)^回数 ÷ ((1 + 月利)^回数 − 1) の1円未満を切り上げる。
     * 年利が0%なら、元本 ÷ 回数の1円未満を切り上げる。分数のまま計算し、丸めは最後の一度だけ。
     */
    private static BigInteger equalPayment(BigInteger principal, BigInteger rateNumerator, int count) {
        if (rateNumerator.signum() == 0) {
            return ceilDivide(principal, BigInteger.valueOf(count));
        }
        // With r = a / d: P * r * (1 + r)^n / ((1 + r)^n - 1) = P * a * (d + a)^n / (d * ((d + a)^n - d^n)).
        BigInteger d = MONTHLY_RATE_DENOMINATOR;
        BigInteger grown = d.add(rateNumerator).pow(count);
        BigInteger numerator = principal.multiply(rateNumerator).multiply(grown);
        BigInteger denominator = d.multiply(grown.subtract(d.pow(count)));
        return ceilDivide(numerator, denominator);
    }

    // UC-018 BR-006: Interest only, the whole principal with the last installment.
    private static List<Amounts> bulletPayment(BigInteger principal, BigInteger rateNumerator, int count) {
        // UC-018 BR-006: The interest is the principal times the monthly rate, rounded down.
        BigInteger interest = monthlyInterest(principal, rateNumerator);
        List<Amounts> amounts = new ArrayList<>();
        for (int number = 1; number <= count; number++) {
            amounts.add(new Amounts(number, number == count ? principal : BigInteger.ZERO, interest));
        }
        return amounts;
    }

    // UC-018 BR-005, BR-006: The interest of a month is the balance times the monthly rate, rounded down.
    private static BigInteger monthlyInterest(BigInteger balance, BigInteger rateNumerator) {
        return balance.multiply(rateNumerator).divide(MONTHLY_RATE_DENOMINATOR);
    }

    // UC-018 BR-007: The same day each month (month-end if missing), moved to the next business day.
    private static LocalDate dueDate(LocalDate drawdownDate, int number, Predicate<LocalDate> isBusinessDay) {
        // plusMonths keeps the day of month and takes the last day of a shorter month; counting each month from
        // the drawdown date (not from the previous due date) keeps the 31st after a February.
        LocalDate date = drawdownDate.plusMonths(number);
        while (!isBusinessDay.test(date)) {
            date = date.plusDays(1);
        }
        return date;
    }

    private static BigInteger ceilDivide(BigInteger numerator, BigInteger denominator) {
        BigInteger[] division = numerator.divideAndRemainder(denominator);
        return division[1].signum() == 0 ? division[0] : division[0].add(BigInteger.ONE);
    }

    private record Amounts(int number, BigInteger principal, BigInteger interest) {
    }

    /**
     * 一回の返済(REPAYMENT_SCHEDULE_ITEM)。
     *
     * @param installmentNo 何回目の返済か
     * @param dueDate       返済日(銀行営業日)
     * @param principal     元本の額
     * @param interest      利息の額
     */
    public record Installment(int installmentNo, LocalDate dueDate, BigDecimal principal, BigDecimal interest) {

        public Installment {
            Objects.requireNonNull(dueDate, "dueDate");
            Objects.requireNonNull(principal, "principal");
            Objects.requireNonNull(interest, "interest");
            if (installmentNo < 1 || principal.signum() < 0 || interest.signum() < 0) {
                throw new IllegalArgumentException("Invalid installment " + installmentNo);
            }
        }

        /** 支払額(元本と利息の合計)。 */
        public BigDecimal payment() {
            return principal.add(interest);
        }
    }
}
