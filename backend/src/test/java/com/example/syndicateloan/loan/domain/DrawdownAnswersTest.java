package com.example.syndicateloan.loan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import com.example.syndicateloan.shared.SharePie;
import com.example.syndicateloan.usecase.UseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 実行できない理由と、依頼額の指定し直し(UC-018 A1、A9、A10、BR-002、BR-005、BR-011)。数値例の id は
 * {@link RepaymentScheduleTest} の EX-114 の続き。参加金融機関 A・B の id は 1・2。
 */
class DrawdownAnswersTest {

    private static final long A = 1;
    private static final long B = 2;
    private static final LocalDate DRAWDOWN_DATE = LocalDate.of(2026, 12, 3);
    /** 拠出の余地は A・B とも 1,000万円(ローンなし)。 */
    private static final DrawdownCapacity CAPACITY = new DrawdownCapacity(
            new SharePie(Map.of(A, BigDecimal.valueOf(10_000_000), B, BigDecimal.valueOf(10_000_000))),
            new SharePie(Map.of()));

    /** 300万円。A は 200万で確定、B は依頼額 100万で未回答(回答の稟議が否決された)。 */
    private static final DrawdownAnswers STUCK = drawdown(3_000_000, RepaymentMethod.BULLET_PAYMENT, 600,
            confirmed(A, 2_000_000, 2_000_000), pending(B, 1_000_000));

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void EX_115_a_stuck_answer_lets_the_amounts_be_specified_again_counting_its_requested_amount() {
        ExecutionCircumstances stalled = onTheDay(Set.of(B));
        assertThat(STUCK.executionBlocker(stalled)).contains(ExecutionBlocker.UNCONFIRMED_ANSWERS);
        assertThat(STUCK.respecifiable(stalled)).isTrue();

        // A 200万(確定、変えない)+ B 100万(未回答の依頼額、変えない)= 300万: 何も変えない
        assertThat(STUCK.respecify(amounts(2_000_000, 1_000_000), CAPACITY, stalled)).isEmpty();
        // A 100万 + B 200万 = 300万: どちらも版が上がり、未回答に戻る
        assertThat(STUCK.respecify(amounts(1_000_000, 2_000_000), CAPACITY, stalled))
                .extracting(DrawdownContribution::organizationId, c -> c.requestedAmount().longValueExact(),
                        DrawdownContribution::answer, DrawdownContribution::requestRevision)
                .containsExactly(tuple(A, 1_000_000L, ContributionAnswer.PENDING, 2),
                        tuple(B, 2_000_000L, ContributionAnswer.PENDING, 2));
        // A 300万 + B 100万(変えない依頼額を数える)= 400万: 引き出す額に合わない
        assertThatThrownBy(() -> STUCK.respecify(amounts(3_000_000, 1_000_000), CAPACITY, stalled))
                .isInstanceOfSatisfying(InvalidInputException.class, e -> assertThat(e.errors())
                        .extracting(FieldError::field).containsExactly("contributions"));
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void an_answer_not_stuck_does_not_let_the_amounts_be_specified_again() {
        ExecutionCircumstances inApproval = onTheDay(Set.of());

        assertThat(STUCK.respecifiable(inApproval)).isFalse();
        assertThatThrownBy(() -> STUCK.respecify(amounts(1_000_000, 2_000_000), CAPACITY, inApproval))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A10: 実行日が銀行営業日でなくなった", businessRules = {"BR-002", "BR-011"})
    void a_drawdown_date_that_is_no_business_day_leaves_only_the_cancellation() {
        ExecutionCircumstances holiday = new ExecutionCircumstances(DRAWDOWN_DATE.minusDays(1), false, Set.of(B));

        // 実行日の前でも、未回答があっても、取り消すだけ
        assertThat(STUCK.executionBlocker(holiday)).contains(ExecutionBlocker.DRAWDOWN_DATE_NOT_BUSINESS_DAY);
        assertThat(STUCK.respecifiable(holiday)).isFalse();
        // 実行日を過ぎていれば、過ぎたことを示す(A5)
        assertThat(STUCK.executionBlocker(new ExecutionCircumstances(DRAWDOWN_DATE.plusDays(1), false, Set.of())))
                .contains(ExecutionBlocker.PAST_DRAWDOWN_DATE);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A9: 返済予定表を作れない", businessRules = {"BR-005"})
    void EX_116_a_schedule_that_cannot_be_made_stops_the_execution() {
        // 10万円を 0% で 600回(EX-114)。A 5万 / B 5万で確定
        DrawdownAnswers equal = drawdown(100_000, RepaymentMethod.EQUAL_INSTALLMENT, 600,
                confirmed(A, 50_000, 50_000), confirmed(B, 50_000, 50_000));
        DrawdownAnswers bullet = drawdown(100_000, RepaymentMethod.BULLET_PAYMENT, 600,
                confirmed(A, 50_000, 50_000), confirmed(B, 50_000, 50_000));

        assertThat(equal.executionBlocker(onTheDay(Set.of()))).contains(ExecutionBlocker.SCHEDULE_NOT_POSSIBLE);
        // 実行日の前でも、作れないことを先に示す
        assertThat(equal.executionBlocker(new ExecutionCircumstances(DRAWDOWN_DATE.minusDays(1), true, Set.of())))
                .contains(ExecutionBlocker.SCHEDULE_NOT_POSSIBLE);
        assertThat(equal.respecifiable(onTheDay(Set.of()))).isFalse();
        // バレット返済なら作れる
        assertThat(bullet.executionBlocker(onTheDay(Set.of()))).isEqualTo(Optional.empty());
    }

    private static ExecutionCircumstances onTheDay(Set<Long> stalled) {
        return new ExecutionCircumstances(DRAWDOWN_DATE, true, stalled);
    }

    private static Map<Long, BigDecimal> amounts(long a, long b) {
        return Map.of(A, BigDecimal.valueOf(a), B, BigDecimal.valueOf(b));
    }

    private static DrawdownContribution confirmed(long organizationId, long requested, long answered) {
        return new DrawdownContribution(9, organizationId, BigDecimal.valueOf(requested), ContributionAnswer.ACCEPTED,
                BigDecimal.valueOf(answered), 1, null);
    }

    private static DrawdownContribution pending(long organizationId, long requested) {
        return new DrawdownContribution(9, organizationId, BigDecimal.valueOf(requested), ContributionAnswer.PENDING,
                null, 1, null);
    }

    private static DrawdownAnswers drawdown(
            long amount, RepaymentMethod method, int months, DrawdownContribution... contributions) {
        DrawdownTerms terms = new DrawdownTerms(BigDecimal.valueOf(amount), "運転資金", DRAWDOWN_DATE, BigDecimal.ZERO,
                months, method);
        return new DrawdownAnswers(9, 7, terms, DrawdownStatus.REQUESTED, null, 1, List.of(contributions));
    }
}
