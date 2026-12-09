package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.SharePie;
import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** ローンへのドローダウンの実行(UC-018 BR-003、BR-004、BR-009)。参加金融機関 A・B の id は 1・2。 */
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

    private static SharePie pie(long a, long b) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        shares.put(A, BigDecimal.valueOf(a));
        shares.put(B, BigDecimal.valueOf(b));
        return new SharePie(shares);
    }
}
