package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.shared.SharePie;
import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 入金の元本と利息を、入金時点のローンのシェアパイで按分する(UC-019 BR-004、UC-016 BR-005)。数値例は
 * docs/brief/05-share-pie-examples.md の EX-21〜EX-25 と、その続きの EX-115 から。参加金融機関 A・B・C の id は
 * 1・2・3 で、登録の古い順も A → B → C。
 */
class RepaymentTest {

    private static final long A = 1;
    private static final long B = 2;
    private static final long C = 3;
    private static final List<Long> REGISTRATION_ORDER = List.of(A, B, C);
    private static final LocalDate RECEIVED_ON = LocalDate.of(2026, 12, 3);
    private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 3, 10, 0);

    /** 数値例の②の後のローン(A 49,000,000 / B 15,000,000 / C 16,000,000)。ファシリティは A 50% / B 30% / C 20%。 */
    private static final Loan AFTER_SECOND_DRAWDOWN =
            new Loan(41L, 7, LoanStatus.ACTIVE, pie(49_000_000, 15_000_000, 16_000_000), 2);

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004"}, requirements = {"NFR-001"})
    void EX_21_apportions_the_principal_by_the_loan_share_pie() {
        Repayment repayment = repay(AFTER_SECOND_DRAWDOWN, item(20_000_000, 0));

        assertThat(amounts(repayment.principalDistribution())).containsExactly(12_250_000L, 3_750_000L, 4_000_000L);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004"})
    void EX_22_does_not_apportion_by_the_facility_share_pie() {
        Repayment repayment = repay(AFTER_SECOND_DRAWDOWN, item(20_000_000, 0));

        // ファシリティの比率なら A 10,000,000 / B 6,000,000 / C 4,000,000
        assertThat(amounts(repayment.principalDistribution()))
                .isNotEqualTo(List.of(10_000_000L, 6_000_000L, 4_000_000L));
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004"}, requirements = {"NFR-001"})
    void EX_23_apportions_the_interest_by_the_loan_share_pie_with_the_yen_left_over_to_the_largest_fraction() {
        Loan afterThirdStep = new Loan(41L, 7, LoanStatus.ACTIVE, pie(36_750_000, 11_250_000, 12_000_000), 3);

        Repayment repayment = repay(afterThirdStep, item(0, 1_000_001));

        // 正確な値は A 612,500.6125 / B 187,500.1875 / C 200,000.2
        assertThat(amounts(repayment.interestDistribution())).containsExactly(612_501L, 187_500L, 200_000L);
        assertThat(amounts(repayment.principalDistribution())).containsExactly(0L, 0L, 0L);
    }

    /** EX-115: 一つの行の元本 20,000,000 円と利息 1,000,001 円を、どちらも入金時点(元本を引く前)のシェアパイで按分する。 */
    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004", "BR-005"}, requirements = {"NFR-001"})
    void EX_115_apportions_the_principal_and_the_interest_of_a_row_by_the_pie_before_the_principal_comes_off() {
        Repayment repayment = repay(AFTER_SECOND_DRAWDOWN, item(20_000_000, 1_000_001));

        assertThat(repayment.principal()).isEqualByComparingTo("20000000");
        assertThat(repayment.interest()).isEqualByComparingTo("1000001");
        assertThat(amounts(repayment.principalDistribution())).containsExactly(12_250_000L, 3_750_000L, 4_000_000L);
        assertThat(amounts(repayment.interestDistribution())).containsExactly(612_501L, 187_500L, 200_000L);
        assertThat(repayment.principalDistribution().total()).isEqualByComparingTo("20000000");
        assertThat(repayment.interestDistribution().total()).isEqualByComparingTo("1000001");
        assertThat(repayment.loanId()).isEqualTo(41L);
        assertThat(repayment.scheduleItemId()).isEqualTo(9L);
        assertThat(repayment.recordedBy()).isEqualTo(5L);
        assertThat(repayment.recordedAt()).isEqualTo(RECORDED_AT);
    }

    /**
     * EX-116: 持分が等しいと、元本 100 円は A 34 / B 33 / C 33、利息 2 円は A 1 / B 1 / C 0(小数部も持分も同じなので、
     * 登録の古い順)。
     */
    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004"}, requirements = {"NFR-001"})
    void EX_116_gives_the_yen_left_over_by_registration_order_when_fractions_and_shares_are_equal() {
        Loan loan = new Loan(42L, 8, LoanStatus.ACTIVE, pie(1_000, 1_000, 1_000), 1);

        Repayment repayment = repay(loan, item(100, 2));

        assertThat(amounts(repayment.principalDistribution())).containsExactly(34L, 33L, 33L);
        assertThat(amounts(repayment.interestDistribution())).containsExactly(1L, 1L, 0L);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004"}, requirements = {"NFR-001"})
    void a_participant_without_a_loan_share_gets_nothing() {
        Loan loan = new Loan(43L, 9, LoanStatus.ACTIVE, pie(3_000_000, 0, 1_000_000), 1);

        Repayment repayment = repay(loan, item(1_000_001, 3));

        assertThat(amounts(repayment.principalDistribution())).containsExactly(750_001L, 0L, 250_000L);
        assertThat(amounts(repayment.interestDistribution())).containsExactly(2L, 0L, 1L);
    }

    @Test
    @UseCase(id = "UC-019", requirements = {"NFR-001"})
    void a_distribution_that_does_not_add_up_to_the_amount_is_not_a_repayment() {
        assertThatThrownBy(() -> new Repayment(null, 41, 9, RECEIVED_ON, yen(100), yen(10), pie(50, 49, 0),
                pie(5, 5, 0), 5, RECORDED_AT)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Repayment(null, 41, 9, RECEIVED_ON, yen(100), yen(10), pie(50, 50, 0),
                pie(5, 5, 1), 5, RECORDED_AT)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Repayment repay(Loan loan, RepaymentScheduleItem item) {
        return Repayment.of(loan, item, RECEIVED_ON, 5, RECORDED_AT, REGISTRATION_ORDER);
    }

    private static RepaymentScheduleItem item(long principal, long interest) {
        return new RepaymentScheduleItem(9, 3, LocalDate.of(2026, 6, 3), 6, LocalDate.of(2026, 12, 3), yen(principal),
                yen(interest), false);
    }

    private static SharePie pie(long a, long b, long c) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        shares.put(A, yen(a));
        shares.put(B, yen(b));
        shares.put(C, yen(c));
        return new SharePie(shares);
    }

    private static List<Long> amounts(SharePie pie) {
        return List.of(pie.shareOf(A).longValueExact(), pie.shareOf(B).longValueExact(), pie.shareOf(C).longValueExact());
    }

    private static BigDecimal yen(long amount) {
        return BigDecimal.valueOf(amount);
    }
}
