package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.shared.BusinessRuleException;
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
 * ローンへのドローダウンの実行(UC-018 BR-003、BR-004、BR-009)と、返済の入金の記録(UC-019 BR-005、BR-006)。
 * 参加金融機関 A・B の id は 1・2。
 */
class LoanTest {

    private static final long A = 1;
    private static final long B = 2;
    private static final SharePie FACILITY = pie(60_000_000, 40_000_000);

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-003"})
    void the_first_drawdown_makes_a_loan_holding_the_contributions_and_being_repaid() {
        Loan loan = Loan.open(7).drawdown(pie(6_000_000, 4_000_000), FACILITY);

        assertThat(loan.id()).isNull();
        assertThat(loan.facilityId()).isEqualTo(7);
        assertThat(loan.status()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(loan.sharePie().shares()).containsExactlyInAnyOrderEntriesOf(
                Map.of(A, BigDecimal.valueOf(6_000_000), B, BigDecimal.valueOf(4_000_000)));
        assertThat(loan.principalBalance()).isEqualByComparingTo("10000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-003", "BR-004"})
    void a_later_drawdown_adds_to_the_same_loan() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(30_000_000, 10_000_000), 3);

        Loan drawn = loan.drawdown(pie(5_000_000, 0), FACILITY);

        assertThat(drawn.id()).isEqualTo(31L);
        assertThat(drawn.version()).isEqualTo(3);
        assertThat(drawn.status()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(drawn.sharePie().shareOf(A)).isEqualByComparingTo("35000000");
        assertThat(drawn.sharePie().shareOf(B)).isEqualByComparingTo("10000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-004"})
    void a_loan_share_may_reach_the_facility_share() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(50_000_000, 0), 0);

        assertThat(loan.drawdown(pie(10_000_000, 40_000_000), FACILITY).sharePie().shares())
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(A, BigDecimal.valueOf(60_000_000), B, BigDecimal.valueOf(40_000_000)));
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-004"})
    void a_loan_share_one_yen_over_the_facility_share_is_refused() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(50_000_000, 0), 0);

        assertThatThrownBy(() -> loan.drawdown(pie(10_000_001, 0), FACILITY))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-009"})
    void a_paid_off_loan_is_being_repaid_again_after_a_drawdown() {
        Loan loan = new Loan(31L, 7, LoanStatus.COMPLETED, pie(0, 0), 5);

        Loan drawn = loan.drawdown(pie(1, 0), FACILITY);

        assertThat(drawn.status()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(drawn.principalBalance()).isEqualByComparingTo("1");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-003"})
    void a_loan_does_not_wait_for_its_first_payment_to_be_repaid() {
        // #102: the first execution, not the first payment (UC-019), makes the loan being repaid
        Loan loan = new Loan(31L, 7, LoanStatus.DRAFT, pie(1_000_000, 0), 0);

        assertThat(loan.drawdown(pie(1_000_000, 0), FACILITY).status()).isEqualTo(LoanStatus.ACTIVE);
    }

    // ---------------------------------------------------------------- UC-019: 返済の入金

    /** UC-019: 今日は 2026-12-03。1回目 2026-11-05、2回目 2026-12-03(今日)、3回目 2027-01-05。 */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-005", "BR-006"})
    void a_repayment_takes_only_its_principal_off_the_loan_shares() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        Loan repaid = loan.repaid(repayment(1, pie(600_000, 400_000), pie(30_000, 20_000)),
                schedule(true, false, false), TODAY);

        assertThat(repaid.id()).isEqualTo(31L);
        assertThat(repaid.version()).isEqualTo(4);
        assertThat(repaid.sharePie().shareOf(A)).isEqualByComparingTo("5400000");
        assertThat(repaid.sharePie().shareOf(B)).isEqualByComparingTo("3600000");
        assertThat(repaid.principalBalance()).isEqualByComparingTo("9000000");
        assertThat(repaid.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void EX_25_a_loan_is_paid_off_once_its_balance_is_zero_and_every_row_is_paid() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        Loan repaid = loan.repaid(repayment(3, pie(6_000_000, 4_000_000), pie(1, 0)), schedule(true, true, true),
                TODAY);

        assertThat(repaid.principalBalance()).isEqualByComparingTo("0");
        assertThat(repaid.sharePie().shares()).containsOnlyKeys(A, B);
        assertThat(repaid.status()).isEqualTo(LoanStatus.COMPLETED);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void a_loan_whose_balance_is_zero_is_not_paid_off_while_a_row_is_unpaid() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        // 元本の残高は 0円になるが、利息だけの行が残っている
        Loan repaid = loan.repaid(repayment(2, pie(6_000_000, 4_000_000), pie(0, 0)), schedule(true, true, false),
                TODAY);

        assertThat(repaid.principalBalance()).isEqualByComparingTo("0");
        assertThat(repaid.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void a_loan_whose_rows_are_all_paid_is_not_paid_off_while_its_balance_is_above_zero() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        Loan repaid = loan.repaid(repayment(3, pie(6_000_000, 3_999_999), pie(0, 0)), schedule(true, true, true),
                TODAY);

        assertThat(repaid.principalBalance()).isEqualByComparingTo("1");
        assertThat(repaid.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void an_overdue_loan_is_being_repaid_again_once_no_past_due_row_is_unpaid() {
        Loan loan = new Loan(31L, 7, LoanStatus.OVERDUE, pie(6_000_000, 4_000_000), 4);

        // 残る入金のない行の返済日は、今日(2回目)と来月(3回目)。今日の行は、まだ返済日を過ぎていない
        Loan repaid = loan.repaid(repayment(1, pie(600_000, 400_000), pie(0, 0)), schedule(true, false, false),
                TODAY);

        assertThat(repaid.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void an_overdue_loan_stays_overdue_while_a_past_due_row_is_unpaid() {
        Loan loan = new Loan(31L, 7, LoanStatus.OVERDUE, pie(6_000_000, 4_000_000), 4);

        // 明日になると、2回目(2026-12-03)は返済日を過ぎている
        Loan repaid = loan.repaid(repayment(1, pie(600_000, 400_000), pie(0, 0)), schedule(true, false, false),
                TODAY.plusDays(1));

        assertThat(repaid.status()).isEqualTo(LoanStatus.OVERDUE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void a_repayment_never_makes_a_loan_overdue() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        // 1回目を記録しても、返済日を過ぎた 2回目が残っている
        Loan repaid = loan.repaid(repayment(1, pie(600_000, 400_000), pie(0, 0)), schedule(true, false, false),
                TODAY.plusDays(1));

        assertThat(repaid.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void an_overdue_loan_is_paid_off_with_its_last_row() {
        Loan loan = new Loan(31L, 7, LoanStatus.OVERDUE, pie(6_000_000, 4_000_000), 4);

        Loan repaid = loan.repaid(repayment(3, pie(6_000_000, 4_000_000), pie(0, 0)), schedule(true, true, true),
                TODAY);

        assertThat(repaid.status()).isEqualTo(LoanStatus.COMPLETED);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-005"})
    void EX_26_a_principal_over_a_loan_share_is_refused() {
        Loan loan = new Loan(31L, 7, LoanStatus.ACTIVE, pie(6_000_000, 4_000_000), 4);

        assertThatThrownBy(() -> loan.repaid(repayment(3, pie(6_000_001, 4_000_000), pie(0, 0)),
                schedule(true, true, true), TODAY)).isInstanceOf(BusinessRuleException.class);
    }

    private static Repayment repayment(long itemId, SharePie principal, SharePie interest) {
        return new Repayment(null, 31, itemId, TODAY, principal.total(), interest.total(), principal, interest, 5,
                LocalDateTime.of(2026, 12, 3, 10, 0));
    }

    /** 3回の返済予定表。引数は各回の入金を記録したか。 */
    private static LoanRepaymentSchedule schedule(boolean first, boolean second, boolean third) {
        return new LoanRepaymentSchedule(List.of(
                row(1, "2026-11-05", 1_000_000, first),
                row(2, "2026-12-03", 1_000_000, second),
                row(3, "2027-01-05", 8_000_000, third)));
    }

    private static RepaymentScheduleItem row(int number, String dueDate, long principal, boolean paid) {
        return new RepaymentScheduleItem(number, 3, LocalDate.of(2026, 10, 5), number, LocalDate.parse(dueDate),
                BigDecimal.valueOf(principal), BigDecimal.valueOf(50_000), paid);
    }

    private static SharePie pie(long a, long b) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        shares.put(A, BigDecimal.valueOf(a));
        shares.put(B, BigDecimal.valueOf(b));
        return new SharePie(shares);
    }
}
