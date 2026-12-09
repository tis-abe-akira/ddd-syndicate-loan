package com.example.syndicateloan.loan.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.usecase.UseCase;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-017 ドローダウンへの拠出を回答する: API の層のテスト(この use case の結合層)。
 *
 * <ul>
 *   <li>コントローラ → サービス → jOOQ → Testcontainers の PostgreSQL。何もモックしない。回答の稟議の判断も、
 *       稟議の API(UC-026)を通す。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc017_answer_drawdown_contribution.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。</li>
 *   <li>業務の「今日」は 2026-12-01(日本時間)に固定する。</li>
 *   <li>拒否の文言は仕様が定めていないので検証しない。Problem Details の type と、直すべき項目(field)を検証する。</li>
 *   <li>リード銀行による依頼額の指定し直しとドローダウンの取消し(UC-018)は、行を直接書き換えて再現する。UC-018 の
 *       API は、確定した拠出額の合計が合わないときだけ指定し直せるため、回答の稟議の途中の版の変化をここでは作れない。
 *       書き換えは UC-018 の実装と同じにする(依頼額の版を1進め、回答を未回答に戻し、稟議から外し、ドローダウンの
 *       版を進める)。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC017AnswerDrawdownContributionApiTest.Config.class)
class UC017AnswerDrawdownContributionApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }

        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId tokyo = ZoneId.of("Asia/Tokyo");
            return Clock.fixed(ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, tokyo).toInstant(), tokyo);
        }
    }

    // テストデータ(R__uc017_answer_drawdown_contribution.sql)
    private static final long LEAD = 17001;
    private static final long A = 17002;
    private static final long B = 17003;
    private static final long LEAD_USER = 17101;
    private static final long LEAD_MANAGER = 17102; // リード銀行の回答の稟議の承認者
    private static final long LEAD_RETIRED = 17103; // 無効
    private static final long A_USER = 17111;
    private static final long A_MANAGER = 17112; // 参加行 A の回答の稟議の承認者
    private static final long A_ADMIN = 17113; // 業務ユーザーではない
    private static final long B_USER = 17121;
    private static final long OTHER_BANK_USER = 17131; // ファシリティに参加していない
    private static final long A_ROUTE_RULE = 17161;
    private static final long LEAD_ROUTE_RULE = 17162;

    /** 依頼中。1,500万円(A 600万 / B 400万 / リード 500万)。拠出の余地は A 800万 / B 1,000万 / リード 1,000万。 */
    private static final long REQUESTED = 17401;
    private static final long CANCELLED = 17402;
    private static final long EXECUTED = 17403;
    /** 依頼中。A の回答は応諾で確定、B は未回答。 */
    private static final long A_CONFIRMED = 17404;
    /** 依頼中。A の回答の稟議 17481 が承認中、B は未回答。 */
    private static final long A_IN_APPROVAL = 17405;
    private static final long SEEDED_REQUEST = 17481;
    private static final long NO_SUCH_DRAWDOWN = 17499;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-017")
    void lists_the_contribution_requests_sent_to_the_users_organization() {
        MvcTestResult result = list(A_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$[*].drawdownId").asArray()
                .containsExactlyInAnyOrder(17401, 17402, 17403, 17404, 17405);
        assertThat(item(result, REQUESTED, "requestedAmount")).isEqualTo(6_000_000);
        assertThat(item(result, REQUESTED, "answer")).isEqualTo("PENDING");
        assertThat(item(result, REQUESTED, "drawdownDate")).isEqualTo("2026-12-15");
        assertThat(item(result, REQUESTED, "blockedReason")).isNull();
        assertThat(item(result, CANCELLED, "blockedReason")).isEqualTo("DRAWDOWN_CANCELLED");
        assertThat(item(result, A_CONFIRMED, "answer")).isEqualTo("ACCEPTED");
    }

    @Test
    @UseCase(id = "UC-017")
    void lists_for_the_lead_bank_the_requests_on_its_own_contribution() {
        MvcTestResult result = list(LEAD_USER);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[*].drawdownId").asArray()
                .containsExactlyInAnyOrder(17401, 17402, 17403);
        assertThat(item(result, REQUESTED, "requestedAmount")).isEqualTo(5_000_000);
    }

    @Test
    @UseCase(id = "UC-017")
    void shows_the_drawdown_terms_the_requested_amount_and_the_contribution_room() {
        MvcTestResult result = open(REQUESTED, A_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.drawdownId").asNumber().isEqualTo(17401);
        json.extractingPath("$.drawdownStatus").asString().isEqualTo("REQUESTED");
        json.extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-15");
        json.extractingPath("$.termMonths").asNumber().isEqualTo(36);
        json.extractingPath("$.repaymentMethod").asString().isEqualTo("BULLET_PAYMENT");
        json.extractingPath("$.organizationId").asNumber().isEqualTo(17002);
        json.extractingPath("$.organizationName").asString().isEqualTo("UC017 参加行A");
        json.extractingPath("$.answer").asString().isEqualTo("PENDING");
        json.extractingPath("$.answeredAmount").isNull();
        json.extractingPath("$.approvalRequestId").isNull();
        json.extractingPath("$.blockedReason").isNull();
        assertThat(number(result, "$.amount")).isEqualByComparingTo("15000000");
        assertThat(number(result, "$.annualInterestRate")).isEqualByComparingTo("1.25");
        assertThat(number(result, "$.requestedAmount")).isEqualByComparingTo("6000000");
        // BR-002: 拠出の余地 = ファシリティの持分 5,000万 − ローンの持分 4,200万
        assertThat(number(result, "$.contributionRoom")).isEqualByComparingTo("8000000");
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-002"})
    void shows_each_participant_its_own_request_and_room() {
        MvcTestResult result = open(REQUESTED, B_USER);

        assertThat(result).hasStatusOk();
        assertThat(number(result, "$.requestedAmount")).isEqualByComparingTo("4000000");
        assertThat(number(result, "$.contributionRoom")).isEqualByComparingTo("10000000");
        assertThat(result).bodyJson().extractingPath("$.organizationName").asString().isEqualTo("UC017 参加行B");
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-001"})
    void proposes_the_approval_route_for_an_accepted_answer() {
        MvcTestResult result = propose(REQUESTED, A_USER, 1, "ACCEPTED", "6000000");

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.drawdownId").asNumber().isEqualTo(17401);
        json.extractingPath("$.requestRevision").asNumber().isEqualTo(1);
        json.extractingPath("$.answer").asString().isEqualTo("ACCEPTED");
        json.extractingPath("$.routeRuleId").asNumber().isEqualTo(17161);
        json.extractingPath("$.title").asString().isNotBlank();
        json.extractingPath("$.steps[*].kind").asArray().containsExactly("MAIN");
        json.extractingPath("$.steps[0].userId").asNumber().isEqualTo(17112);
        json.extractingPath("$.steps[0].positionName").asString().isEqualTo("課長");
        assertThat(number(result, "$.amount")).isEqualByComparingTo("6000000");
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-001", "BR-004"})
    void submits_the_answer_for_approval_and_leaves_it_pending() {
        Map<Long, List<String>> othersBefore = contributionsExcept(REQUESTED, A);
        List<String> drawdownBefore = drawdownRow(REQUESTED);

        MvcTestResult result = submit(REQUESTED, A_USER, 1, "ACCEPTED", "6000000", A_ROUTE_RULE, A_MANAGER);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("IN_APPROVAL");
        long requestId = requestId(result);
        // Success postcondition: 回答と拠出額を条件とする回答の稟議が申請されている
        assertThat(jdbc.queryForObject("""
                select organization_id || ' ' || subject_type || ' ' || status
                from workflow.approval_request where id = ?
                """, String.class, requestId)).isEqualTo("17002 DRAWDOWN_CONTRIBUTION IN_APPROVAL");
        // BR-004: 経路属性は拠出額、条件は依頼額・回答・拠出額
        assertThat(attributes(requestId)).containsOnlyKeys("amount");
        assertThat(attributes(requestId).get("amount")).isEqualByComparingTo("6000000");
        assertThat(conditions(requestId)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "requested_amount", "6000000", "answer", "ACCEPTED", "contribution_amount", "6000000"));
        // Success postcondition: 自社の回答は、稟議の承認を待つ未回答のまま
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "PENDING", null, "1",
                String.valueOf(requestId));
        // step 6: 自社の回答が稟議にかかっていることを示す
        MvcTestResult opened = open(REQUESTED, A_USER);
        assertThat(opened).bodyJson().extractingPath("$.approvalRequestId").asNumber().isEqualTo((int) requestId);
        assertThat(opened).bodyJson().extractingPath("$.answer").asString().isEqualTo("PENDING");
        // ドローダウンと、他の参加金融機関の回答は変わらない
        assertThat(contributionsExcept(REQUESTED, A)).isEqualTo(othersBefore);
        assertThat(drawdownRow(REQUESTED)).isEqualTo(drawdownBefore);
        // 回答が確定するまで、リード銀行にはお知らせが届かない
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-001", "BR-004"})
    void the_lead_bank_answers_its_own_contribution_through_its_own_route() {
        MvcTestResult proposal = propose(REQUESTED, LEAD_USER, 1, "ACCEPTED", "5000000");
        assertThat(proposal).hasStatusOk();
        assertThat(proposal).bodyJson().extractingPath("$.routeRuleId").asNumber().isEqualTo(17162);
        assertThat(proposal).bodyJson().extractingPath("$.steps[0].userId").asNumber().isEqualTo(17102);

        MvcTestResult result = submit(REQUESTED, LEAD_USER, 1, "ACCEPTED", "5000000", LEAD_ROUTE_RULE, LEAD_MANAGER);

        assertThat(result).hasStatus(201);
        long requestId = requestId(result);
        assertThat(jdbc.queryForObject("select organization_id from workflow.approval_request where id = ?",
                Long.class, requestId)).isEqualTo(LEAD);
        assertThat(contribution(REQUESTED, LEAD)).containsExactly("5000000", "PENDING", null, "1",
                String.valueOf(requestId));
    }

    // ---------------------------------------------------------------- BR-003: 承認で確定する

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_final_approval_confirms_the_accepted_answer_and_notifies_the_lead_bank() {
        Map<Long, List<String>> othersBefore = contributionsExcept(REQUESTED, A);
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "APPROVE");

        // 確定した拠出額が、ドローダウンの配分になる
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "ACCEPTED", "6000000", "1",
                String.valueOf(requestId));
        MvcTestResult opened = open(REQUESTED, A_USER);
        assertThat(opened).bodyJson().extractingPath("$.answer").asString().isEqualTo("ACCEPTED");
        assertThat(number(opened, "$.answeredAmount")).isEqualByComparingTo("6000000");
        // 確定したら、リード銀行の担当者にお知らせが届く(無効な利用者を除く)
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
        assertThat(confirmationNotices(REQUESTED)).doesNotContain(LEAD_RETIRED);
        assertThat(contributionsExcept(REQUESTED, A)).isEqualTo(othersBefore);
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_final_approval_confirms_an_increased_answer() {
        long requestId = submitted(REQUESTED, A_USER, "INCREASED", "8000000");

        decide(requestId, A_MANAGER, "APPROVE");

        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "INCREASED", "8000000", "1",
                String.valueOf(requestId));
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_final_approval_confirms_a_declined_answer_of_zero_yen() {
        long requestId = submitted(REQUESTED, A_USER, "DECLINED", "0");

        decide(requestId, A_MANAGER, "APPROVE");

        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "DECLINED", "0", "1",
                String.valueOf(requestId));
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_lead_banks_own_answer_is_confirmed_by_its_approval() {
        long requestId = submitted(REQUESTED, LEAD_USER, "ACCEPTED", "5000000");

        decide(requestId, LEAD_MANAGER, "APPROVE");

        assertThat(contribution(REQUESTED, LEAD)).containsExactly("5000000", "ACCEPTED", "5000000", "1",
                String.valueOf(requestId));
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_last_confirmed_answer_tells_the_lead_bank_that_the_answers_are_complete() {
        confirmedAsAccepted(REQUESTED, B);
        confirmedAsAccepted(REQUESTED, LEAD);
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "APPROVE");

        // すべての参加金融機関の回答が確定したら、リード銀行の担当者に、回答がそろったことも届く(無効な利用者を除く)
        assertThat(answersCompleteNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
        // 確定したことのお知らせも、これまでどおり届く
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
        // お知らせを開くと、ドローダウンの実行の画面に移る(UC-018)
        assertThat(mvc.get().uri("/api/drawdowns/{id}/execution", REQUESTED)
                .header("X-Acting-User", String.valueOf(LEAD_USER))
                .exchange()).bodyJson().extractingPath("$.contributions[*].answer").asArray()
                .containsOnly("ACCEPTED");
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void the_answers_are_not_complete_while_another_participant_has_not_answered() {
        confirmedAsAccepted(REQUESTED, B);
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "APPROVE");

        // リード銀行の回答が未回答のまま: 確定したことだけが届き、回答がそろったことは届かない
        assertThat(confirmationNotices(REQUESTED)).containsExactlyInAnyOrder(LEAD_USER, LEAD_MANAGER);
        assertThat(answersCompleteNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void a_rejected_last_answer_does_not_complete_the_answers() {
        confirmedAsAccepted(REQUESTED, B);
        confirmedAsAccepted(REQUESTED, LEAD);
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "REJECT");

        assertThat(answersCompleteNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A5: 回答の稟議を出し直せない", businessRules = {"BR-003"})
    void a_rejected_answer_stays_pending_and_cannot_be_drafted_again_unchanged() {
        Map<Long, List<String>> othersBefore = contributionsExcept(REQUESTED, A);
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "REJECT");

        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                requestId)).isEqualTo("REJECTED");
        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("6000000", "PENDING", null);
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
        assertThat(contributionsExcept(REQUESTED, A)).isEqualTo(othersBefore);
        // A5: 否決された依頼額への回答の稟議は出し直せない
        MvcTestResult again = propose(REQUESTED, A_USER, 1, "ACCEPTED", "6000000");
        assertProblem(again, 409, "/problems/approval-not-allowed");
        assertThat(again).bodyJson().extractingPath("$.reason").asString().isEqualTo("REJECTED");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A5: 回答の稟議を出し直せない", businessRules = {"BR-003"})
    void a_rejected_answer_cannot_be_drafted_again_even_with_another_answer() {
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");
        decide(requestId, A_MANAGER, "REJECT");

        // 回答と拠出額を変えても、同じ依頼額への回答の稟議は出し直せない(再起案 UC-029 もしない)
        MvcTestResult again = propose(REQUESTED, A_USER, 1, "DECLINED", "0");

        assertProblem(again, 409, "/problems/approval-not-allowed");
        assertThat(again).bodyJson().extractingPath("$.reason").asString().isEqualTo("REJECTED");
        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("6000000", "PENDING", null);
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void an_approval_after_the_drawdown_was_executed_does_not_confirm_the_answer() {
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");
        // リード銀行がドローダウンを実行した(UC-018。クラスの説明のとおり行を書き換える)
        jdbc.update("update loan.drawdown set status = 'EXECUTED', executed_at = timestamp '2026-12-15 10:00:00', version = version + 1 where id = ?", REQUESTED);

        decide(requestId, A_MANAGER, "APPROVE");

        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                requestId)).isEqualTo("APPROVED");
        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("6000000", "PENDING", null);
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void an_approval_after_the_drawdown_was_cancelled_does_not_confirm_the_answer() {
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");
        // リード銀行がドローダウンを取り消した(UC-018。クラスの説明のとおり行を書き換える)
        jdbc.update("update loan.drawdown set status = 'CANCELLED', version = version + 1 where id = ?", REQUESTED);

        decide(requestId, A_MANAGER, "APPROVE");

        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                requestId)).isEqualTo("APPROVED");
        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("6000000", "PENDING", null);
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-003"})
    void a_sent_back_answer_is_not_confirmed() {
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        decide(requestId, A_MANAGER, "SEND_BACK");

        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("6000000", "PENDING", null);
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
    }

    // ---------------------------------------------------------------- BR-004、BR-005: 依頼額の版

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-004", "BR-005"})
    void a_new_requested_amount_is_answered_while_the_old_answer_is_in_approval_and_the_old_approval_confirms_nothing() {
        long oldRequest = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");
        // リード銀行が依頼額を指定し直した(UC-018。クラスの説明のとおり行を書き換える): A 600万 → 700万、リード 500万 → 400万。
        // A の回答は未回答に戻り、新しい依頼額に対して回答し直す(BR-005)
        respecify(A, "7000000", 2);
        respecify(LEAD, "4000000", 2);

        MvcTestResult opened = open(REQUESTED, A_USER);
        assertThat(opened).bodyJson().extractingPath("$.requestRevision").asNumber().isEqualTo(2);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").isNull();
        // BR-004: 前の依頼額の回答の稟議が判断の途中でも、新しい依頼額への回答の稟議を起案できる
        assertThat(propose(REQUESTED, A_USER, 2, "ACCEPTED", "7000000")).hasStatusOk();
        MvcTestResult newSubmission = submit(REQUESTED, A_USER, 2, "ACCEPTED", "7000000", A_ROUTE_RULE, A_MANAGER);
        assertThat(newSubmission).hasStatus(201);
        long newRequest = requestId(newSubmission);
        assertThat(conditions(newRequest)).containsEntry("requested_amount", "7000000");

        // BR-005: 指定し直す前の依頼額で起案した回答の稟議は、承認されても回答を確定させない
        decide(oldRequest, A_MANAGER, "APPROVE");
        assertThat(contribution(REQUESTED, A)).containsExactly("7000000", "PENDING", null, "2",
                String.valueOf(newRequest));
        assertThat(confirmationNotices(REQUESTED)).isEmpty();

        decide(newRequest, A_MANAGER, "APPROVE");
        assertThat(contribution(REQUESTED, A)).containsExactly("7000000", "ACCEPTED", "7000000", "2",
                String.valueOf(newRequest));
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-005"})
    void an_approval_of_the_old_requested_amount_leaves_the_answer_pending() {
        long oldRequest = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");
        respecify(A, "7000000", 2);
        respecify(LEAD, "4000000", 2);

        decide(oldRequest, A_MANAGER, "APPROVE");

        assertThat(contribution(REQUESTED, A)).containsExactly("7000000", "PENDING", null, "2", null);
        assertThat(confirmationNotices(REQUESTED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-005"})
    void an_answer_to_the_requested_amount_shown_before_it_was_specified_again_is_refused() {
        assertThat(open(REQUESTED, A_USER)).bodyJson().extractingPath("$.requestRevision").asNumber().isEqualTo(1);
        respecify(A, "7000000", 2);
        respecify(LEAD, "4000000", 2);

        assertProblem(propose(REQUESTED, A_USER, 1, "ACCEPTED", "6000000"), 409, "/problems/concurrent-change");
        assertProblem(submit(REQUESTED, A_USER, 1, "ACCEPTED", "6000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/concurrent-change");
        assertNoAnswerRequest(REQUESTED, A);
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A1: 依頼に回答できない", businessRules = {"BR-005"})
    void a_confirmed_answer_cannot_be_changed() {
        MvcTestResult opened = open(A_CONFIRMED, A_USER);

        assertThat(opened).hasStatusOk();
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("ANSWER_CONFIRMED");
        assertThat(opened).bodyJson().extractingPath("$.answer").asString().isEqualTo("ACCEPTED");
        assertProblem(propose(A_CONFIRMED, A_USER, 1, "INCREASED", "3000000"), 409, "/problems/business-rule");
        assertProblem(submit(A_CONFIRMED, A_USER, 1, "INCREASED", "3000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/business-rule");
        assertThat(contribution(A_CONFIRMED, A)).containsExactly("2000000", "ACCEPTED", "2000000", "1", null);
        assertNoAnswerRequest(A_CONFIRMED, A);
        // 他の参加金融機関の未回答の依頼には、回答できる
        assertThat(open(A_CONFIRMED, B_USER)).bodyJson().extractingPath("$.blockedReason").isNull();
    }

    // ---------------------------------------------------------------- A1: 依頼に回答できない

    @Test
    @UseCase(id = "UC-017", scenario = "A1: 依頼に回答できない")
    void a_cancelled_drawdown_cannot_be_answered() {
        MvcTestResult opened = open(CANCELLED, A_USER);

        assertThat(opened).hasStatusOk();
        assertThat(opened).bodyJson().extractingPath("$.drawdownStatus").asString().isEqualTo("CANCELLED");
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_CANCELLED");
        assertProblem(propose(CANCELLED, A_USER, 1, "ACCEPTED", "2000000"), 409, "/problems/business-rule");
        assertProblem(submit(CANCELLED, A_USER, 1, "ACCEPTED", "2000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/business-rule");
        assertThat(contribution(CANCELLED, A)).containsExactly("2000000", "PENDING", null, "1", null);
        assertNoAnswerRequest(CANCELLED, A);
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A1: 依頼に回答できない")
    void an_executed_drawdown_cannot_be_answered() {
        MvcTestResult opened = open(EXECUTED, A_USER);

        assertThat(opened).hasStatusOk();
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_EXECUTED");
        assertProblem(propose(EXECUTED, A_USER, 1, "INCREASED", "6000000"), 409, "/problems/business-rule");
        assertProblem(submit(EXECUTED, A_USER, 1, "INCREASED", "6000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/business-rule");
        assertThat(contribution(EXECUTED, A)).containsExactly("5000000", "ACCEPTED", "5000000", "1", null);
        assertNoAnswerRequest(EXECUTED, A);
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A1: 依頼に回答できない")
    void a_request_whose_answer_is_already_in_approval_cannot_be_answered_again() {
        MvcTestResult opened = open(A_IN_APPROVAL, A_USER);

        assertThat(opened).hasStatusOk();
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("APPROVAL_IN_PROGRESS");
        assertThat(opened).bodyJson().extractingPath("$.approvalRequestId").asNumber().isEqualTo(17481);
        assertProblem(propose(A_IN_APPROVAL, A_USER, 1, "INCREASED", "3000000"), 409, "/problems/business-rule");
        assertProblem(submit(A_IN_APPROVAL, A_USER, 1, "INCREASED", "3000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/business-rule");
        assertThat(contribution(A_IN_APPROVAL, A)).containsExactly("2000000", "PENDING", null, "1",
                String.valueOf(SEEDED_REQUEST));
        assertThat(answerRequests(A_IN_APPROVAL, A)).containsExactly(SEEDED_REQUEST);
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A1: 依頼に回答できない")
    void the_answer_just_submitted_cannot_be_submitted_twice() {
        long requestId = submitted(REQUESTED, A_USER, "ACCEPTED", "6000000");

        assertThat(open(REQUESTED, A_USER)).bodyJson().extractingPath("$.blockedReason").asString()
                .isEqualTo("APPROVAL_IN_PROGRESS");
        assertProblem(submit(REQUESTED, A_USER, 1, "INCREASED", "7000000", A_ROUTE_RULE, A_MANAGER), 409,
                "/problems/business-rule");
        assertThat(answerRequests(REQUESTED, A)).containsExactly(requestId);
    }

    // ---------------------------------------------------------------- A2: 拠出の余地を超える

    @Test
    @UseCase(id = "UC-017", scenario = "A2: 拠出額が拠出の余地を超える", businessRules = {"BR-002"})
    void accepts_an_increase_up_to_the_contribution_room() {
        MvcTestResult result = propose(REQUESTED, A_USER, 1, "INCREASED", "8000000");

        assertThat(result).hasStatusOk();
        assertThat(number(result, "$.amount")).isEqualByComparingTo("8000000");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A2: 拠出額が拠出の余地を超える", businessRules = {"BR-002"})
    void refuses_an_increase_one_yen_over_the_contribution_room_and_shows_the_room() {
        MvcTestResult result = propose(REQUESTED, A_USER, 1, "INCREASED", "8000001");

        assertInvalid(result, "amount");
        // A2: システムが、自社の拠出の余地を示す
        assertThat(messageOf(result, "amount")).contains("8,000,000");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A2: 拠出額が拠出の余地を超える", businessRules = {"BR-002"},
            requirements = {"NFR-002"})
    void an_answer_over_the_room_is_not_submitted() {
        Map<Long, List<String>> othersBefore = contributionsExcept(REQUESTED, A);
        List<String> drawdownBefore = drawdownRow(REQUESTED);

        assertInvalid(submit(REQUESTED, A_USER, 1, "INCREASED", "8000001", A_ROUTE_RULE, A_MANAGER), "amount");

        assertNoAnswerRequest(REQUESTED, A);
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "PENDING", null, "1", null);
        // Failure postcondition: ドローダウンと、他の参加金融機関の回答は変わらない
        assertThat(contributionsExcept(REQUESTED, A)).isEqualTo(othersBefore);
        assertThat(drawdownRow(REQUESTED)).isEqualTo(drawdownBefore);
    }

    // ---------------------------------------------------------------- A3: 回答と拠出額が合わない

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void refuses_an_acceptance_one_yen_below_the_requested_amount() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "ACCEPTED", "5999999"), "amount");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void refuses_an_acceptance_one_yen_above_the_requested_amount() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "ACCEPTED", "6000001"), "amount");
    }

    @Test
    @UseCase(id = "UC-017", businessRules = {"BR-001", "BR-006"})
    void a_participant_asked_for_zero_yen_can_answer() {
        // UC-016 の按分の端数で、A への依頼額が0円になった(合計は変えない)
        jdbc.update("update loan.drawdown_contribution set requested_amount = 0 where drawdown_id = ? and organization_id = ?",
                REQUESTED, A);
        jdbc.update("update loan.drawdown_contribution set requested_amount = 11000000 where drawdown_id = ? and organization_id = ?",
                REQUESTED, LEAD);

        assertThat(propose(REQUESTED, A_USER, 1, "ACCEPTED", "0")).hasStatusOk();
        assertThat(propose(REQUESTED, A_USER, 1, "DECLINED", "0")).hasStatusOk();
        assertThat(propose(REQUESTED, A_USER, 1, "INCREASED", "1")).hasStatusOk();
        assertInvalid(propose(REQUESTED, A_USER, 1, "INCREASED", "0"), "amount");

        long requestId = submitted(REQUESTED, A_USER, "INCREASED", "1");
        decide(requestId, A_MANAGER, "APPROVE");
        assertThat(contribution(REQUESTED, A).subList(0, 3)).containsExactly("0", "INCREASED", "1");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void accepts_a_decline_of_zero_yen() {
        MvcTestResult result = propose(REQUESTED, A_USER, 1, "DECLINED", "0");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.answer").asString().isEqualTo("DECLINED");
        assertThat(number(result, "$.amount")).isEqualByComparingTo("0");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void refuses_a_decline_of_one_yen() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "DECLINED", "1"), "amount");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void refuses_an_increase_equal_to_the_requested_amount() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "INCREASED", "6000000"), "amount");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"})
    void accepts_an_increase_one_yen_above_the_requested_amount() {
        MvcTestResult result = propose(REQUESTED, A_USER, 1, "INCREASED", "6000001");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.answer").asString().isEqualTo("INCREASED");
        assertThat(number(result, "$.amount")).isEqualByComparingTo("6000001");
    }

    @Test
    @UseCase(id = "UC-017", scenario = "A3: 回答と拠出額が合わない", businessRules = {"BR-001"},
            requirements = {"NFR-002"})
    void a_mismatching_answer_is_not_submitted() {
        assertInvalid(submit(REQUESTED, A_USER, 1, "DECLINED", "1", A_ROUTE_RULE, A_MANAGER), "amount");

        assertNoAnswerRequest(REQUESTED, A);
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "PENDING", null, "1", null);
    }

    // ---------------------------------------------------------------- 入力の誤り(step 3、4)

    @Test
    @UseCase(id = "UC-017")
    void refuses_an_answer_without_a_choice_and_an_amount() {
        assertInvalid(propose(REQUESTED, A_USER, 1, null, null), "answer", "amount");
    }

    @Test
    @UseCase(id = "UC-017")
    void refuses_an_answer_other_than_accept_decline_or_increase() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "PENDING", "6000000"), "answer");
    }

    @Test
    @UseCase(id = "UC-017")
    void refuses_an_amount_that_is_not_a_whole_number_of_yen() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "INCREASED", "6000000.5"), "amount");
    }

    @Test
    @UseCase(id = "UC-017")
    void refuses_a_negative_amount() {
        assertInvalid(propose(REQUESTED, A_USER, 1, "DECLINED", "-1"), "amount");
    }

    // ---------------------------------------------------------------- A4: 起案せずに終える

    @Test
    @UseCase(id = "UC-017", scenario = "A4: 担当者が稟議を起案せずに終える")
    void ending_without_drafting_records_nothing() {
        int requestsBefore = answerRequestCount(A);

        assertThat(propose(REQUESTED, A_USER, 1, "INCREASED", "7000000")).hasStatusOk();

        // 入力は記録されない。自社の回答は未回答のまま残る
        assertThat(answerRequestCount(A)).isEqualTo(requestsBefore);
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "PENDING", null, "1", null);
        assertThat(open(REQUESTED, A_USER)).bodyJson().extractingPath("$.blockedReason").isNull();
    }

    // ---------------------------------------------------------------- 前提条件、NFR-002、NFR-007

    @Test
    @UseCase(id = "UC-017", requirements = {"NFR-007"})
    void a_bank_that_does_not_take_part_in_the_facility_does_not_see_the_request() {
        assertProblem(open(REQUESTED, OTHER_BANK_USER), 404, "/problems/not-found");
        assertProblem(propose(REQUESTED, OTHER_BANK_USER, 1, "ACCEPTED", "6000000"), 404, "/problems/not-found");
        assertProblem(submit(REQUESTED, OTHER_BANK_USER, 1, "ACCEPTED", "6000000", A_ROUTE_RULE, A_MANAGER), 404,
                "/problems/not-found");
        MvcTestResult listed = list(OTHER_BANK_USER);
        assertThat(listed).hasStatusOk();
        assertThat(listed).bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    @UseCase(id = "UC-017")
    void a_drawdown_that_does_not_exist_is_not_found() {
        assertProblem(open(NO_SUCH_DRAWDOWN, A_USER), 404, "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-017")
    void a_user_who_is_not_a_business_user_cannot_answer() {
        assertProblem(list(A_ADMIN), 403, "/problems/forbidden");
        assertProblem(open(REQUESTED, A_ADMIN), 403, "/problems/forbidden");
        assertProblem(propose(REQUESTED, A_ADMIN, 1, "ACCEPTED", "6000000"), 403, "/problems/forbidden");
        assertProblem(submit(REQUESTED, A_ADMIN, 1, "ACCEPTED", "6000000", A_ROUTE_RULE, A_MANAGER), 403,
                "/problems/forbidden");
        assertNoAnswerRequest(REQUESTED, A);
    }

    @Test
    @UseCase(id = "UC-017", requirements = {"NFR-002"})
    void a_failed_submission_records_neither_the_approval_request_nor_the_answer() {
        // 承認経路に、他社の利用者を入れる(UC-024 A5)
        MvcTestResult result = submit(REQUESTED, A_USER, 1, "ACCEPTED", "6000000", A_ROUTE_RULE, OTHER_BANK_USER);

        assertProblem(result, 400, "/problems/invalid-input");
        assertNoAnswerRequest(REQUESTED, A);
        assertThat(contribution(REQUESTED, A)).containsExactly("6000000", "PENDING", null, "1", null);
    }

    // ---------------------------------------------------------------- helpers

    private MvcTestResult list(long userId) {
        return mvc.get().uri("/api/drawdown-contributions")
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult open(long drawdownId, long userId) {
        return mvc.get().uri("/api/drawdowns/{id}/contribution", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult propose(long drawdownId, long userId, int revision, String answer, String amount) {
        return mvc.post().uri("/api/drawdowns/{id}/contribution/approval-proposal", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requestRevision": %d, "answer": %s, "amount": %s}
                        """.formatted(revision, quoted(answer), amount))
                .exchange();
    }

    private MvcTestResult submit(long drawdownId, long userId, int revision, String answer, String amount,
            long routeRuleId, long approverId) {
        return mvc.post().uri("/api/drawdowns/{id}/contribution/approval-request", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requestRevision": %d, "answer": %s, "amount": %s,
                         "routeRuleId": %d, "routeRuleVersion": 0, "title": "拠出の回答", "body": "本文",
                         "steps": [{"kind": "MAIN", "order": 1, "userId": %d}]}
                        """.formatted(revision, quoted(answer), amount, routeRuleId, approverId))
                .exchange();
    }

    /** 依頼額の版 1 への回答の稟議を申請し、稟議の id を返す。 */
    private long submitted(long drawdownId, long userId, String answer, String amount) {
        long routeRule = userId == LEAD_USER ? LEAD_ROUTE_RULE : A_ROUTE_RULE;
        long approver = userId == LEAD_USER ? LEAD_MANAGER : A_MANAGER;
        MvcTestResult result = submit(drawdownId, userId, 1, answer, amount, routeRule, approver);
        assertThat(result).hasStatus(201);
        return requestId(result);
    }

    /** 稟議の承認者が、稟議の API(UC-026)で判断する。 */
    private void decide(long requestId, long approverId, String decision) {
        int version = jdbc.queryForObject("select version from workflow.approval_request where id = ?",
                Integer.class, requestId);
        assertThat(mvc.post().uri("/api/approval-requests/{id}/decisions", requestId)
                .header("X-Acting-User", String.valueOf(approverId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"decision": "%s", "comment": "判断のコメント", "viewedVersion": %d}
                        """.formatted(decision, version))
                .exchange()).hasStatusOk();
    }

    /**
     * リード銀行が依頼額を指定し直した後の拠出(UC-018 A2)。UC-018 の実装と同じく、回答は未回答に戻り、稟議から外れ、
     * ドローダウンの版が進む。
     */
    private void respecify(long organizationId, String requestedAmount, int revision) {
        jdbc.update("""
                update loan.drawdown_contribution
                set requested_amount = ?, request_revision = ?, answer = 'PENDING', answered_amount = null,
                    approval_request_id = null
                where drawdown_id = ? and organization_id = ?
                """, new BigDecimal(requestedAmount), revision, REQUESTED, organizationId);
        jdbc.update("update loan.drawdown set version = version + 1 where id = ?", REQUESTED);
    }

    /** ほかの参加金融機関の回答が、応諾で確定している(回答の稟議の承認は済んでいる)。 */
    private void confirmedAsAccepted(long drawdownId, long organizationId) {
        jdbc.update("""
                update loan.drawdown_contribution set answer = 'ACCEPTED', answered_amount = requested_amount
                where drawdown_id = ? and organization_id = ?
                """, drawdownId, organizationId);
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static String content(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long requestId(MvcTestResult result) {
        return ((Number) JsonPath.read(content(result), "$.requestId")).longValue();
    }

    private static BigDecimal number(MvcTestResult result, String path) {
        return new BigDecimal(JsonPath.read(content(result), path).toString());
    }

    /** 一覧の中の、ドローダウンの依頼の項目。 */
    private static Object item(MvcTestResult result, long drawdownId, String field) {
        List<Object> values = JsonPath.read(content(result),
                "$[?(@.drawdownId == %d)].%s".formatted(drawdownId, field));
        assertThat(values).hasSize(1);
        return values.getFirst();
    }

    private static String messageOf(MvcTestResult result, String field) {
        List<String> messages = JsonPath.read(content(result), "$.errors[?(@.field == '%s')].message".formatted(field));
        return String.join(" ", messages);
    }

    private void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").asString().isEqualTo(type);
    }

    private void assertInvalid(MvcTestResult result, String... fields) {
        assertProblem(result, 400, "/problems/invalid-input");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsOnly((Object[]) fields);
    }

    /** 依頼額、回答、確定した拠出額、依頼額の版、回答の稟議。 */
    private List<String> contribution(long drawdownId, long organizationId) {
        return jdbc.queryForObject("""
                select requested_amount, answer, answered_amount, request_revision, approval_request_id
                from loan.drawdown_contribution where drawdown_id = ? and organization_id = ?
                """, (rs, n) -> java.util.Arrays.asList(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5)), drawdownId, organizationId);
    }

    private Map<Long, List<String>> contributionsExcept(long drawdownId, long organizationId) {
        Map<Long, List<String>> others = new LinkedHashMap<>();
        jdbc.queryForList("""
                select organization_id from loan.drawdown_contribution
                where drawdown_id = ? and organization_id <> ? order by organization_id
                """, Long.class, drawdownId, organizationId)
                .forEach(id -> others.put(id, contribution(drawdownId, id)));
        return others;
    }

    /** 状態、額、版。 */
    private List<String> drawdownRow(long drawdownId) {
        return jdbc.queryForObject("select status, amount, version from loan.drawdown where id = ?",
                (rs, n) -> List.of(rs.getString(1), rs.getString(2), rs.getString(3)), drawdownId);
    }

    private Map<String, BigDecimal> attributes(long requestId) {
        Map<String, BigDecimal> attributes = new LinkedHashMap<>();
        jdbc.query("select name, value from workflow.approval_attribute where request_id = ?",
                rs -> {
                    attributes.put(rs.getString(1), rs.getBigDecimal(2));
                }, requestId);
        return attributes;
    }

    private Map<String, String> conditions(long requestId) {
        Map<String, String> conditions = new LinkedHashMap<>();
        jdbc.query("select name, value from workflow.approval_condition where request_id = ?",
                rs -> {
                    conditions.put(rs.getString(1), rs.getString(2));
                }, requestId);
        return conditions;
    }

    /** 参加金融機関の、ドローダウンへの回答の稟議(稟議の対象は、ドローダウンと参加金融機関で始まる)。 */
    private List<Long> answerRequests(long drawdownId, long organizationId) {
        return jdbc.queryForList("""
                select id from workflow.approval_request
                where organization_id = ? and subject_type = 'DRAWDOWN_CONTRIBUTION' and subject_ref like ?
                order by id
                """, Long.class, organizationId, "%:" + drawdownId + ":" + organizationId + ":%");
    }

    private int answerRequestCount(long organizationId) {
        return jdbc.queryForObject("select count(*) from workflow.approval_request where organization_id = ?",
                Integer.class, organizationId);
    }

    private void assertNoAnswerRequest(long drawdownId, long organizationId) {
        assertThat(answerRequests(drawdownId, organizationId)).isEmpty();
    }

    /** BR-003: 回答がそろったお知らせ(ドローダウンの実行の画面に移る、UC-018)を受け取った利用者。 */
    private List<Long> answersCompleteNotices(long drawdownId) {
        return jdbc.queryForList("select recipient_id from notification.notice where subject_ref = ?", Long.class,
                "drawdown-execution:" + drawdownId);
    }

    /** BR-003: 回答の確定で、ドローダウンについてのお知らせを受け取った利用者。 */
    private List<Long> confirmationNotices(long drawdownId) {
        return jdbc.queryForList("select recipient_id from notification.notice where subject_ref = ?", Long.class,
                "drawdown:" + drawdownId);
    }
}
