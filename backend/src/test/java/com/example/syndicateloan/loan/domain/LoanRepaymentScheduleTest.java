package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * ローンの返済予定表で、入金を記録する行を選び(UC-019 step 2、BR-008)、入金を確かめる(step 5)。今日は 2026-12-03。
 *
 * <p>ドローダウン 10(実行日 2026-09-03): 1回目 2026-10-05(記録済み)、2回目 2026-11-05、3回目 2026-12-03、4回目
 * 2027-01-05。ドローダウン 20(実行日 2026-10-02): 1回目 2026-11-04、2回目 2026-12-04。
 */
class LoanRepaymentScheduleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    private static final RepaymentScheduleItem D10_1 = item(101, 10, "2026-09-03", 1, "2026-10-05", 100_000, 2_500, true);
    private static final RepaymentScheduleItem D10_2 = item(102, 10, "2026-09-03", 2, "2026-11-05", 100_000, 2_400, false);
    private static final RepaymentScheduleItem D10_3 = item(103, 10, "2026-09-03", 3, "2026-12-03", 100_000, 2_300, false);
    private static final RepaymentScheduleItem D10_4 = item(104, 10, "2026-09-03", 4, "2027-01-05", 100_000, 2_200, false);
    private static final RepaymentScheduleItem D20_1 = item(201, 20, "2026-10-02", 1, "2026-11-04", 0, 5_000, false);
    private static final RepaymentScheduleItem D20_2 = item(202, 20, "2026-10-02", 2, "2026-12-04", 600_000, 5_000, false);
    private static final LoanRepaymentSchedule SCHEDULE =
            new LoanRepaymentSchedule(List.of(D10_1, D10_2, D10_3, D10_4, D20_1, D20_2));

    // ---------------------------------------------------------------- step 2、BR-008

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-008"})
    void shows_the_oldest_unpaid_due_row_of_each_drawdown_by_due_date() {
        assertThat(SCHEDULE.recordable(TODAY)).containsExactly(D20_1, D10_2);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-008"})
    void a_row_due_today_is_shown_and_one_due_tomorrow_is_not() {
        LoanRepaymentSchedule schedule = SCHEDULE.paid(102).paid(201);

        // 10 の 3回目は今日が返済日、20 の 2回目は明日が返済日
        assertThat(schedule.recordable(TODAY)).containsExactly(D10_3);
        assertThat(schedule.recordable(TODAY.plusDays(1))).extracting(RepaymentScheduleItem::id)
                .containsExactly(103L, 202L);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A1: 記録する行がない")
    void shows_no_row_when_every_due_row_is_paid() {
        assertThat(SCHEDULE.paid(102).paid(103).paid(201).recordable(TODAY)).isEmpty();
        assertThat(new LoanRepaymentSchedule(List.of()).recordable(TODAY)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-008"})
    void rows_of_two_drawdowns_due_the_same_day_follow_the_drawdown_order() {
        RepaymentScheduleItem later = item(301, 30, "2026-10-02", 1, "2026-11-05", 1, 0, false);
        RepaymentScheduleItem earlier = item(401, 5, "2026-10-02", 1, "2026-11-05", 1, 0, false);

        assertThat(new LoanRepaymentSchedule(List.of(later, earlier)).recordable(TODAY))
                .containsExactly(earlier, later);
    }

    // ---------------------------------------------------------------- step 5: BR-001、BR-002、BR-008、A2、A6、A7

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-001"})
    void the_amount_equal_to_the_row_is_accepted() {
        assertThat(SCHEDULE.blocker(D10_2, yen(102_400), TODAY)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A2: 入金額が行の額と違う", businessRules = {"BR-001"})
    void an_amount_one_yen_short_or_over_the_row_is_refused() {
        assertThat(SCHEDULE.blocker(D10_2, yen(102_399), TODAY)).contains(RepaymentBlocker.AMOUNT_MISMATCH);
        assertThat(SCHEDULE.blocker(D10_2, yen(102_401), TODAY)).contains(RepaymentBlocker.AMOUNT_MISMATCH);
        // 元本だけ、利息だけも違う
        assertThat(SCHEDULE.blocker(D10_2, yen(100_000), TODAY)).contains(RepaymentBlocker.AMOUNT_MISMATCH);
        assertThat(SCHEDULE.blocker(D10_2, yen(2_400), TODAY)).contains(RepaymentBlocker.AMOUNT_MISMATCH);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A7: 選んだ行を記録できない", businessRules = {"BR-002"})
    void a_paid_row_is_refused() {
        assertThat(SCHEDULE.blocker(D10_1, yen(102_500), TODAY)).contains(RepaymentBlocker.ALREADY_PAID);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A7: 選んだ行を記録できない", businessRules = {"BR-001", "BR-003"})
    void a_row_due_tomorrow_is_refused_and_one_due_today_is_accepted() {
        LoanRepaymentSchedule schedule = SCHEDULE.paid(102).paid(201);

        // 返済日の来ていない行には、今日以前で返済日以降の入金日がない。入金日(A3)ではなく行(A7)で断る
        assertThat(schedule.itemFor(input(202L, TODAY, 605_000), TODAY)).isEqualTo(D20_2);
        assertThat(schedule.blocker(D20_2, yen(605_000), TODAY)).contains(RepaymentBlocker.NOT_DUE);
        assertThat(schedule.blocker(D10_3, yen(102_300), TODAY)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A6: 選んだ行より前に入金のない行がある", businessRules = {"BR-008"})
    void a_later_row_is_refused_while_an_older_row_of_its_drawdown_is_unpaid() {
        assertThat(SCHEDULE.blocker(D10_3, yen(102_300), TODAY)).contains(RepaymentBlocker.OLDER_ITEM_UNPAID);
        assertThat(SCHEDULE.olderUnpaid(D10_3)).contains(D10_2);
        // 古い行を記録すれば、記録できる
        assertThat(SCHEDULE.paid(102).blocker(D10_3, yen(102_300), TODAY)).isEmpty();
        // ほかのドローダウンの入金のない行は関係ない(20 の 1回目は 10 の 2回目より古い)
        assertThat(SCHEDULE.olderUnpaid(D10_2)).isEmpty();
    }

    // ---------------------------------------------------------------- step 5: A3、入力の形

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-003"})
    void accepts_a_receipt_today_and_one_on_the_due_date() {
        assertThat(SCHEDULE.itemFor(input(102L, TODAY, 102_400), TODAY)).isEqualTo(D10_2);
        assertThat(SCHEDULE.itemFor(input(102L, LocalDate.of(2026, 11, 5), 102_400), TODAY)).isEqualTo(D10_2);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A3: 入金日が正しくない", businessRules = {"BR-003"})
    void refuses_a_receipt_tomorrow_or_the_day_before_the_due_date() {
        assertInvalid(() -> SCHEDULE.itemFor(input(102L, TODAY.plusDays(1), 102_400), TODAY), "receivedOn");
        assertInvalid(() -> SCHEDULE.itemFor(input(102L, LocalDate.of(2026, 11, 4), 102_400), TODAY), "receivedOn");
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A3: 入金日が正しくない")
    void reports_every_empty_or_malformed_field_at_once() {
        assertInvalid(() -> SCHEDULE.itemFor(new RepaymentInput(null, null, null), TODAY),
                "scheduleItemId", "receivedOn", "amount");
        assertInvalid(() -> SCHEDULE.itemFor(new RepaymentInput(102L, TODAY, new BigDecimal("102400.5")), TODAY),
                "amount");
        assertInvalid(() -> SCHEDULE.itemFor(new RepaymentInput(102L, TODAY, yen(-1)), TODAY), "amount");
        // 小数点以下が 0 だけなら円単位の整数
        assertThat(SCHEDULE.itemFor(new RepaymentInput(102L, TODAY, new BigDecimal("102400.00")), TODAY))
                .isEqualTo(D10_2);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-001"})
    void refuses_a_row_of_another_loan() {
        assertInvalid(() -> SCHEDULE.itemFor(input(999L, TODAY, 1), TODAY), "scheduleItemId");
    }

    // ---------------------------------------------------------------- BR-006 の材料

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void a_row_due_yesterday_is_past_due_and_one_due_today_is_not() {
        // 10 の 2回目と 20 の 1回目を記録した。入金のない行で最も早い返済日は今日(10 の 3回目)
        LoanRepaymentSchedule schedule = SCHEDULE.paid(102).paid(201);

        assertThat(schedule.hasPastDueUnpaid(TODAY)).isFalse();
        assertThat(schedule.hasPastDueUnpaid(TODAY.plusDays(1))).isTrue();
        assertThat(SCHEDULE.hasPastDueUnpaid(TODAY)).isTrue();
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void every_row_is_paid_only_after_the_last_one() {
        LoanRepaymentSchedule allButOne = SCHEDULE.paid(102).paid(103).paid(104).paid(201);

        assertThat(allButOne.allPaid()).isFalse();
        assertThat(allButOne.paid(202).allPaid()).isTrue();
    }

    private static RepaymentScheduleItem item(long id, long drawdownId, String drawdownDate, int installmentNo,
            String dueDate, long principal, long interest, boolean paid) {
        return new RepaymentScheduleItem(id, drawdownId, LocalDate.parse(drawdownDate), installmentNo,
                LocalDate.parse(dueDate), yen(principal), yen(interest), paid);
    }

    private static RepaymentInput input(Long itemId, LocalDate receivedOn, long amount) {
        return new RepaymentInput(itemId, receivedOn, yen(amount));
    }

    private static BigDecimal yen(long amount) {
        return BigDecimal.valueOf(amount);
    }

    private static void assertInvalid(Runnable call, String... fields) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(InvalidInputException.class,
                e -> assertThat(e.errors()).extracting(FieldError::field).containsExactly(fields));
    }
}
