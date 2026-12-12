package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.loan.domain.RepaymentSchedule.Installment;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.domain.BankBusinessDays;
import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * 返済予定表(UC-018 BR-005〜BR-008、C-005)を、数値例で確かめる。
 *
 * <p>数値例の id は EX-101 から(docs/brief の EX-01〜EX-35 とぶつからないように)。期待値は、仕様の式を分数のまま
 * 計算し、丸めを一度だけした値(実装とは別に計算した)。各例で、元本の合計が引き出した額に等しいこと(BR-008)も確かめる。
 */
class RepaymentScheduleTest {

    /** 祝日を登録していない銀行営業日(土日と12月31日〜1月3日が休み)。 */
    private static final Predicate<LocalDate> NO_HOLIDAYS = date -> BankBusinessDays.isBusinessDay(date, d -> false);

    /** 金額の例の実行日。返済日は毎月15日前後になる。 */
    private static final LocalDate DRAWDOWN_DATE = LocalDate.of(2027, 1, 15);

    // ---------------------------------------------------------------- BR-005: 元利均等返済

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_101_equal_installments_pay_a_constant_amount_and_the_last_takes_the_rest() {
        RepaymentSchedule schedule = equal(1_000_000, "1.2", 12);

        // 月利 0.1%。支払額 83,875.6… を切り上げて 83,876 円
        assertThat(schedule.installments()).hasSize(12);
        assertInstallment(schedule, 1, 82_876, 1_000);
        assertInstallment(schedule, 2, 82_959, 917);
        assertInstallment(schedule, 3, 83_042, 834);
        assertInstallment(schedule, 11, 83_709, 167);
        schedule.installments().subList(0, 11)
                .forEach(i -> assertThat(i.payment()).isEqualByComparingTo("83876"));
        // 最終回の元本は元本の残りの全額。支払額はその元本と利息の合計
        assertInstallment(schedule, 12, 83_788, 83);
        assertThat(schedule.installments().get(11).payment()).isEqualByComparingTo("83871");
        assertThat(schedule.principalTotal()).isEqualByComparingTo("1000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_102_rounds_the_payment_up_and_the_interest_down() {
        RepaymentSchedule schedule = equal(12_000_000, "2.5", 2);

        // 支払額の正確な値は 6,018,756.50… なので 6,018,757 円(切り上げ)
        assertInstallment(schedule, 1, 5_993_757, 25_000);
        assertThat(schedule.installments().getFirst().payment()).isEqualByComparingTo("6018757");
        // 2回目の利息の正確な値は 6,006,243 × 2.5% ÷ 12 = 12,513.006… なので 12,513 円(切り捨て)
        assertInstallment(schedule, 2, 6_006_243, 12_513);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("12000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_103_at_zero_percent_the_principal_divided_by_the_count_is_rounded_up() {
        RepaymentSchedule schedule = equal(10_000_000, "0", 3);

        // 10,000,000 ÷ 3 = 3,333,333.33… を切り上げて 3,333,334 円。最終回は残りの 3,333,332 円
        assertInstallment(schedule, 1, 3_333_334, 0);
        assertInstallment(schedule, 2, 3_333_334, 0);
        assertInstallment(schedule, 3, 3_333_332, 0);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("10000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_104_at_zero_percent_a_principal_divisible_by_the_count_is_not_rounded() {
        RepaymentSchedule schedule = equal(9_000_000, "0", 3);

        assertInstallment(schedule, 1, 3_000_000, 0);
        assertInstallment(schedule, 2, 3_000_000, 0);
        assertInstallment(schedule, 3, 3_000_000, 0);
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_105_a_single_installment_repays_everything_with_one_month_of_interest() {
        RepaymentSchedule schedule = equal(1_000_000, "2.4", 1);

        assertThat(schedule.installments()).hasSize(1);
        assertInstallment(schedule, 1, 1_000_000, 2_000);
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_106_a_three_year_schedule_adds_up_to_the_amount_drawn() {
        RepaymentSchedule schedule = equal(30_000_000, "1.875", 36);

        assertInstallment(schedule, 1, 810_767, 46_875);
        assertInstallment(schedule, 2, 812_034, 45_608);
        assertInstallment(schedule, 35, 854_969, 2_673);
        assertInstallment(schedule, 36, 856_258, 1_337);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("30000000");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"}, requirements = {"NFR-001"})
    void EX_107_the_longest_term_of_600_months_adds_up_to_the_amount_drawn() {
        RepaymentSchedule schedule = equal(100_000_000, "3", 600);

        assertThat(schedule.installments()).hasSize(600);
        assertInstallment(schedule, 1, 71_978, 250_000);
        assertInstallment(schedule, 600, 319_781, 799);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("100000000");
        assertThat(schedule.installments().getLast().dueDate()).isEqualTo(LocalDate.of(2077, 1, 15));
    }

    // ---------------------------------------------------------------- BR-006: バレット返済

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-006", "BR-008"}, requirements = {"NFR-001"})
    void EX_108_a_bullet_payment_pays_interest_only_and_the_whole_principal_last() {
        RepaymentSchedule schedule = bullet(10_000_001, "1.5", 3);

        // 利息は 10,000,001 × 1.5% ÷ 12 = 12,500.00125 を切り捨てて 12,500 円
        assertInstallment(schedule, 1, 0, 12_500);
        assertInstallment(schedule, 2, 0, 12_500);
        assertInstallment(schedule, 3, 10_000_001, 12_500);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("10000001");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-006", "BR-008"}, requirements = {"NFR-001"})
    void EX_109_a_bullet_payment_at_zero_percent_has_no_interest() {
        RepaymentSchedule schedule = bullet(5_000_000, "0", 2);

        assertInstallment(schedule, 1, 0, 0);
        assertInstallment(schedule, 2, 5_000_000, 0);
    }

    // ---------------------------------------------------------------- BR-007: 返済日

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-007"}, requirements = {"C-005"})
    void EX_110_due_dates_keep_the_day_of_month_or_the_month_end_and_move_to_the_next_business_day() {
        RepaymentSchedule schedule = RepaymentSchedule.of(
                terms(1_200_000, "1", 12, RepaymentMethod.BULLET_PAYMENT, LocalDate.of(2027, 3, 31)), NO_HOLIDAYS);

        assertThat(schedule.installments()).extracting(Installment::dueDate).containsExactly(
                LocalDate.of(2027, 4, 30), // 4月に31日はないので月末(金)
                LocalDate.of(2027, 5, 31), // 前の回から数えず、実行日から数えるので31日に戻る
                LocalDate.of(2027, 6, 30),
                LocalDate.of(2027, 8, 2), // 7月31日は土曜なので翌営業日
                LocalDate.of(2027, 8, 31),
                LocalDate.of(2027, 9, 30),
                LocalDate.of(2027, 11, 1), // 10月31日は日曜
                LocalDate.of(2027, 11, 30),
                LocalDate.of(2028, 1, 4), // 12月31日〜1月3日は休み
                LocalDate.of(2028, 1, 31),
                LocalDate.of(2028, 2, 29), // うるう年の月末
                LocalDate.of(2028, 3, 31));
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-007"}, requirements = {"C-005"})
    void EX_111_a_month_end_on_a_weekend_moves_to_the_next_month() {
        RepaymentSchedule schedule = RepaymentSchedule.of(
                terms(1_000_000, "1", 2, RepaymentMethod.BULLET_PAYMENT, LocalDate.of(2027, 1, 29)), NO_HOLIDAYS);

        // 2027年2月に29日はなく月末の28日は日曜なので、翌営業日の3月1日
        assertThat(schedule.installments()).extracting(Installment::dueDate)
                .containsExactly(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 29));
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-007"}, requirements = {"C-005"})
    void EX_112_a_registered_holiday_is_not_a_due_date() {
        Set<LocalDate> holidays = Set.of(LocalDate.of(2027, 5, 31));
        RepaymentSchedule schedule = RepaymentSchedule.of(
                terms(1_000_000, "1", 2, RepaymentMethod.EQUAL_INSTALLMENT, LocalDate.of(2027, 3, 31)),
                date -> BankBusinessDays.isBusinessDay(date, holidays::contains));

        assertThat(schedule.installments()).extracting(Installment::dueDate)
                .containsExactly(LocalDate.of(2027, 4, 30), LocalDate.of(2027, 6, 1));
    }

    // ---------------------------------------------------------------- BR-008: 元本の合計

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-005", "BR-008"})
    void EX_113_the_principal_lasting_until_the_last_installment_makes_a_schedule() {
        // 3 ÷ 3 = 1 円ずつ。元本は最終回で尽きる(許可側の境界)
        RepaymentSchedule schedule = equal(3, "0", 3);

        assertThat(RepaymentSchedule.canBeMade(terms(3, "0", 3, RepaymentMethod.EQUAL_INSTALLMENT, DRAWDOWN_DATE)))
                .isTrue();
        assertInstallment(schedule, 1, 1, 0);
        assertInstallment(schedule, 2, 1, 0);
        assertInstallment(schedule, 3, 1, 0);
        assertThat(schedule.principalTotal()).isEqualByComparingTo("3");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A9: 返済予定表を作れない", businessRules = {"BR-005"})
    void EX_117_no_schedule_is_made_when_the_principal_reaches_zero_before_the_last_installment() {
        // 2 ÷ 3 を切り上げて 1 円ずつ。2回目で元本が0円になり、最終回の元本が0円になる(拒否側の境界)
        assertThatThrownBy(() -> equal(2, "0", 3)).isInstanceOf(BusinessRuleException.class);
        assertThat(RepaymentSchedule.canBeMade(terms(2, "0", 3, RepaymentMethod.EQUAL_INSTALLMENT, DRAWDOWN_DATE)))
                .isFalse();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A9: 返済予定表を作れない", businessRules = {"BR-005", "BR-008"})
    void EX_114_no_schedule_is_made_when_the_principal_would_run_out_before_the_last_installment() {
        // 1 ÷ 3 を切り上げて 1 円。1回目で元本が尽き、2回目の元本(1円)が残りを超える。元本の合計が引き出した額に
        // 等しい予定表は BR-005 の決め方では作れないので、作らない(A9)
        assertThatThrownBy(() -> equal(1, "0", 3)).isInstanceOf(BusinessRuleException.class);
        assertThat(RepaymentSchedule.canBeMade(terms(1, "0", 3, RepaymentMethod.EQUAL_INSTALLMENT, DRAWDOWN_DATE)))
                .isFalse();
        // 0% で 100,000 円を 600 回: 167 円 × 599 回 = 100,033 円が元本を超える
        assertThatThrownBy(() -> equal(100_000, "0", 600)).isInstanceOf(BusinessRuleException.class);
        assertThat(RepaymentSchedule.canBeMade(
                terms(100_000, "0", 600, RepaymentMethod.EQUAL_INSTALLMENT, DRAWDOWN_DATE))).isFalse();
        // バレット返済は、最終回に元本の全額を払うので、いつでも作れる(BR-006)
        assertThat(RepaymentSchedule.canBeMade(terms(1, "0", 3, RepaymentMethod.BULLET_PAYMENT, DRAWDOWN_DATE)))
                .isTrue();
    }

    private static RepaymentSchedule equal(long amount, String rate, int months) {
        return RepaymentSchedule.of(terms(amount, rate, months, RepaymentMethod.EQUAL_INSTALLMENT, DRAWDOWN_DATE),
                NO_HOLIDAYS);
    }

    private static RepaymentSchedule bullet(long amount, String rate, int months) {
        return RepaymentSchedule.of(terms(amount, rate, months, RepaymentMethod.BULLET_PAYMENT, DRAWDOWN_DATE),
                NO_HOLIDAYS);
    }

    private static DrawdownTerms terms(
            long amount, String rate, int months, RepaymentMethod method, LocalDate drawdownDate) {
        return new DrawdownTerms(BigDecimal.valueOf(amount), "設備資金", drawdownDate, new BigDecimal(rate), months,
                method);
    }

    private static void assertInstallment(RepaymentSchedule schedule, int number, long principal, long interest) {
        List<Installment> installments = schedule.installments();
        Installment installment = installments.get(number - 1);
        assertThat(installment.installmentNo()).isEqualTo(number);
        assertThat(installment.principal()).as("principal of %d", number).isEqualByComparingTo(String.valueOf(principal));
        assertThat(installment.interest()).as("interest of %d", number).isEqualByComparingTo(String.valueOf(interest));
    }
}
