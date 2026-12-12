package com.example.syndicateloan.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * シェアパイの按分(UC-016 BR-005)を、Share Pie の数値例(docs/brief/05-share-pie-examples.md の EX-xx)で確かめる。
 * 参加金融機関 A・B・C の id は 1・2・3 で、登録の古い順も A → B → C とする(数値例の「投資家 ID 順」と同じ並び)。
 */
class SharePieTest {

    private static final long A = 1;
    private static final long B = 2;
    private static final long C = 3;
    private static final List<Long> REGISTRATION_ORDER = List.of(A, B, C);

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_01_apportions_exactly_when_no_yen_is_left_over() {
        SharePie pie = pie(50_000_000, 30_000_000, 20_000_000);

        assertThat(amounts(pie.apportion(yen(50_000_000), REGISTRATION_ORDER)))
                .containsExactly(25_000_000L, 15_000_000L, 10_000_000L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_02_gives_the_yen_left_over_to_the_largest_fraction() {
        SharePie pie = pie(50_000_000, 30_000_000, 20_000_000);

        // 正確な値は A 5,000,000.5 / B 3,000,000.3 / C 2,000,000.2
        assertThat(amounts(pie.apportion(yen(10_000_001), REGISTRATION_ORDER)))
                .containsExactly(5_000_001L, 3_000_000L, 2_000_000L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_03_gives_the_yen_left_over_by_registration_order_when_fractions_and_shares_are_equal() {
        SharePie pie = pie(1, 1, 1);

        assertThat(amounts(pie.apportion(yen(100), REGISTRATION_ORDER))).containsExactly(34L, 33L, 33L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_03_follows_the_registration_order_rather_than_the_id_order() {
        SharePie pie = pie(1, 1, 1);

        assertThat(amounts(pie.apportion(yen(100), List.of(C, A, B)))).containsExactly(33L, 33L, 34L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_04_apportions_by_a_pie_whose_ratios_moved_away_from_the_facility() {
        SharePie loan = pie(49_000_000, 15_000_000, 16_000_000);

        // 正確な値は A 612,500.6125 / B 187,500.1875 / C 200,000.2
        assertThat(amounts(loan.apportion(yen(1_000_001), REGISTRATION_ORDER)))
                .containsExactly(612_501L, 187_500L, 200_000L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_the_yen_left_over_to_the_larger_share_when_fractions_are_equal() {
        SharePie pie = pie(50_000_000, 30_000_000, 20_000_000);

        // 正確な値は A 2.5 / B 1.5 / C 1.0。A と B の小数部が同じなので、持分の大きい A へ
        assertThat(amounts(pie.apportion(yen(5), REGISTRATION_ORDER))).containsExactly(3L, 1L, 1L);
    }

    /** EX-05: 合計は金額に等しく、各参加金融機関の値は正確な値の切り捨て以上・切り上げ以下。 */
    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_05_adds_up_to_the_amount_and_stays_between_the_floor_and_the_ceiling() {
        Random random = new Random(20261201L);
        for (int i = 0; i < 1_000; i++) {
            int participants = 1 + random.nextInt(8);
            Map<Long, BigDecimal> shares = new LinkedHashMap<>();
            List<Long> order = new ArrayList<>();
            for (long id = 1; id <= participants; id++) {
                shares.put(id, yen(1 + random.nextInt(1_000_000_000)));
                order.add(id);
            }
            SharePie pie = new SharePie(shares);
            BigDecimal amount = yen(random.nextLong(1_000_000_000_000L));

            SharePie apportioned = pie.apportion(amount, order);

            assertThat(apportioned.total()).isEqualByComparingTo(amount);
            shares.forEach((id, share) -> {
                BigDecimal exact = amount.multiply(share);
                BigDecimal floor = exact.divide(pie.total(), 0, RoundingMode.FLOOR);
                BigDecimal ceiling = exact.divide(pie.total(), 0, RoundingMode.CEILING);
                assertThat(apportioned.shareOf(id)).isBetween(floor, ceiling);
            });
        }
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"})
    void EX_06_cannot_apportion_by_a_pie_without_shares() {
        SharePie pie = pie(0, 0, 0);

        assertThatThrownBy(() -> pie.apportion(yen(1), REGISTRATION_ORDER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-004"}, requirements = {"NFR-001"})
    void EX_07_adds_a_drawdown_to_the_loan_share_by_share() {
        SharePie loan = pie(25_000_000, 15_000_000, 10_000_000);

        SharePie drawn = loan.plus(pie(24_000_000, 0, 6_000_000));

        assertThat(amounts(drawn)).containsExactly(49_000_000L, 15_000_000L, 16_000_000L);
        assertThat(drawn.total()).isEqualByComparingTo("80000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-003", "BR-004"})
    void plus_on_an_empty_pie_gives_the_contributions() {
        SharePie drawn = new SharePie(Map.of()).plus(pie(5_000_000, 3_000_000, 2_000_000));

        assertThat(amounts(drawn)).containsExactly(5_000_000L, 3_000_000L, 2_000_000L);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void EX_21_takes_a_principal_repayment_off_the_loan_share_by_share() {
        SharePie loan = pie(49_000_000, 15_000_000, 16_000_000);

        SharePie repaid = loan.minus(pie(12_250_000, 3_750_000, 4_000_000));

        assertThat(amounts(repaid)).containsExactly(36_750_000L, 11_250_000L, 12_000_000L);
        assertThat(repaid.total()).isEqualByComparingTo("60000000");
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-005"})
    void EX_08_refuses_to_take_off_more_than_a_share() {
        SharePie loan = pie(36_750_000, 11_250_000, 12_000_000);

        assertThatThrownBy(() -> loan.minus(pie(36_750_001, 11_250_000, 12_000_000)))
                .isInstanceOf(BusinessRuleException.class);
        // 境界: 持分ちょうどなら 0円になる
        assertThat(amounts(loan.minus(pie(36_750_000, 11_250_000, 12_000_000)))).containsExactly(0L, 0L, 0L);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-005"})
    void refuses_to_take_off_from_a_participant_without_a_share() {
        SharePie loan = new SharePie(Map.of(A, yen(1_000)));

        assertThatThrownBy(() -> loan.minus(new SharePie(Map.of(B, yen(1)))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(loan.minus(new SharePie(Map.of(B, yen(0)))).shares()).containsOnlyKeys(A);
    }

    private static SharePie pie(long a, long b, long c) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        shares.put(A, yen(a));
        shares.put(B, yen(b));
        shares.put(C, yen(c));
        return new SharePie(shares);
    }

    private static BigDecimal yen(long amount) {
        return BigDecimal.valueOf(amount);
    }

    private static List<Long> amounts(SharePie pie) {
        return List.of(pie.shareOf(A).longValueExact(), pie.shareOf(B).longValueExact(), pie.shareOf(C).longValueExact());
    }
}
