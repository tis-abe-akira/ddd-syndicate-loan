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
import java.util.ArrayList;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-018 ドローダウンを実行する: API の層のテスト(この use case の結合層)。
 *
 * <ul>
 *   <li>コントローラ → サービス → jOOQ → Testcontainers の PostgreSQL。何もモックしない。回答の稟議の判断は、
 *       稟議の API(UC-026)を通す。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc018_execute_drawdown.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。別の操作の割り込みと原子性(NFR-002)の
 *       テストだけは、本番と同じくサービスのトランザクションで動かし、専用のドローダウンを使う。</li>
 *   <li>業務の「今日」は 2026-12-03(木、日本時間)に固定する。</li>
 *   <li>返済予定表の期待値は、仕様(BR-005〜BR-007、C-005)の式から、分数で別に計算した値。</li>
 *   <li>拒否の文言は仕様が定めていないので検証しない。Problem Details の type と、画面が示す値(理由、回答が確定して
 *       いない参加金融機関、足りない額か超える額、実行日)、直すべき項目(field)を検証する。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC018ExecuteDrawdownApiTest.Config.class)
class UC018ExecuteDrawdownApiTest {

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
            return Clock.fixed(ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, tokyo).toInstant(), tokyo);
        }
    }

    // テストデータ(R__uc018_execute_drawdown.sql)
    private static final long LEAD = 18001;
    private static final long A = 18002;
    private static final long B = 18003;
    private static final long OTHER_BANK = 18004;
    private static final long BORROWER = 18005;
    private static final long LEAD_USER = 18101;
    private static final long LEAD_RETIRED = 18103; // 無効
    private static final long LEAD_ADMIN = 18104; // 業務ユーザーではない
    private static final long A_USER = 18111;
    private static final long B_MANAGER = 18122; // 参加行 B の回答の稟議の承認者
    private static final long OTHER_BANK_USER = 18131; // ファシリティに参加していない
    private static final long BORROWER_USER = 18141;
    private static final long BORROWER_RETIRED = 18142; // 無効

    /** 初回(ローンなし)。1,000万円、元利均等 12か月、年 1.2%。A 500万 / B 300万 / リード 200万で確定。版 3。 */
    private static final long READY = 18401;
    private static final long F_READY = 18301;
    /** 2回目(ローン 18452)。600万円、バレット 3か月、年 1.5%。A 応諾 300万 / B 辞退 / リード 増額 300万。版 3。 */
    private static final long SECOND = 18402;
    private static final long F_SECOND = 18302;
    private static final long SECOND_LOAN = 18452;
    /** A のローンの持分が、ファシリティの持分ちょうどになる。版 2。 */
    private static final long EXACT_SHARE = 18403;
    private static final long F_EXACT_SHARE = 18303;
    /** A のローンの持分が、ファシリティの持分を 1円超える。版 2。 */
    private static final long OVER_SHARE = 18404;
    private static final long F_OVER_SHARE = 18304;
    /** 完済済みのローン(版 3)への 200万円。版 2。 */
    private static final long ON_COMPLETED = 18405;
    private static final long F_ON_COMPLETED = 18305;
    /** A だけ確定、B とリードは未回答。版 1。 */
    private static final long UNCONFIRMED = 18406;
    /** 合計が 400万足りない(確定 600万 / 1,000万)。拠出の余地は A 500万 / B 1,000万 / リード 500万。版 3。 */
    private static final long SHORT = 18407;
    private static final long F_SHORT = 18307;
    /** 合計が 100万超える(確定 700万 / 600万)。版 2。 */
    private static final long OVER = 18408;
    /** 実行日は明日 2026-12-04。版 2。 */
    private static final long TOMORROW = 18409;
    /** 実行日は昨日 2026-12-02。版 2。 */
    private static final long YESTERDAY = 18410;
    /** A は確定、B の回答の稟議 18481 が承認中。版 1。 */
    private static final long LAST_ANSWER = 18411;
    private static final long LAST_ANSWER_REQUEST = 18481;
    /** トランザクションの外で動かすテスト用。版 2。 */
    private static final long RACE = 18412;
    private static final long F_RACE = 18312;
    private static final long RACE_FIRST = 18413;
    private static final long F_RACE_FIRST = 18313;
    private static final long ATOMIC = 18414;
    private static final long F_ATOMIC = 18314;
    private static final long ATOMIC_SHORT = 18415;
    /** A 辞退(版 999)/ B 辞退(版 998)。合計が 200万足りない。版 2。 */
    private static final long REVISIONS = 18416;
    /** 10万円、元利均等 600か月、年 0%。A・B 5万ずつ確定。最終回より前に元本がなくなる(A9)。版 2。 */
    private static final long NO_SCHEDULE = 18419;
    private static final long F_NO_SCHEDULE = 18317;
    private static final long EXECUTED = 18417;
    private static final long CANCELLED = 18418;
    private static final long NO_SUCH_DRAWDOWN = 18499;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-018")
    void shows_the_confirmed_contributions_and_their_total() {
        MvcTestResult result = open(READY, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.drawdownId").asNumber().isEqualTo(18401);
        json.extractingPath("$.facilityId").asNumber().isEqualTo(18301);
        json.extractingPath("$.status").asString().isEqualTo("REQUESTED");
        json.extractingPath("$.version").asNumber().isEqualTo(3);
        json.extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-03");
        json.extractingPath("$.termMonths").asNumber().isEqualTo(12);
        json.extractingPath("$.repaymentMethod").asString().isEqualTo("EQUAL_INSTALLMENT");
        json.extractingPath("$.executedAt").isNull();
        json.extractingPath("$.blockedReason").isNull();
        json.extractingPath("$.loanVersion").isNull();
        json.extractingPath("$.loanShares").asArray().isEmpty();
        json.extractingPath("$.schedule").asArray().isEmpty();
        assertThat(number(result, "$.amount")).isEqualByComparingTo("10000000");
        assertThat(number(result, "$.annualInterestRate")).isEqualByComparingTo("1.2");
        // step 2: 各参加金融機関の確定した拠出額と、その合計
        json.extractingPath("$.contributions[*].organizationId").asArray().containsExactly(18001, 18002, 18003);
        assertThat(contributionField(result, A, "organizationName")).isEqualTo("UC018 参加行A");
        assertThat(contributionField(result, A, "answer")).isEqualTo("ACCEPTED");
        assertThat(contributionAmount(result, A, "confirmedAmount")).isEqualByComparingTo("5000000");
        assertThat(contributionAmount(result, B, "confirmedAmount")).isEqualByComparingTo("3000000");
        assertThat(contributionAmount(result, LEAD, "confirmedAmount")).isEqualByComparingTo("2000000");
        assertThat(contributionAmount(result, A, "requestedAmount")).isEqualByComparingTo("5000000");
        assertThat(contributionField(result, A, "requestRevision")).isEqualTo(1);
        assertThat(number(result, "$.confirmedTotal")).isEqualByComparingTo("10000000");
        assertThat(number(result, "$.difference")).isEqualByComparingTo("0");
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("0");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-001", "BR-002", "BR-003", "BR-004", "BR-005", "BR-007", "BR-008"},
            requirements = {"NFR-001", "C-005"})
    void executes_the_first_drawdown_makes_the_loan_and_the_repayment_schedule() {
        MvcTestResult result = execute(READY, LEAD_USER, 3, null);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        // step 7: 実行済み
        json.extractingPath("$.status").asString().isEqualTo("EXECUTED");
        json.extractingPath("$.executedAt").asString().isEqualTo("2026-12-03T10:00:00");
        json.extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_EXECUTED");
        json.extractingPath("$.loanVersion").isNotNull();
        // step 8 / BR-003、BR-004: ローンを作り、シェアパイに確定した拠出額を足す
        assertThat(loanShare(result, A)).isEqualByComparingTo("5000000");
        assertThat(loanShare(result, B)).isEqualByComparingTo("3000000");
        assertThat(loanShare(result, LEAD)).isEqualByComparingTo("2000000");
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("10000000");
        assertThat(loanCount(F_READY)).isEqualTo(1);
        assertThat(loanShares(F_READY)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 5_000_000L, B, 3_000_000L, LEAD, 2_000_000L));
        // BR-003: 初回の実行で作ったローンは返済中
        assertThat(loanStatus(F_READY)).isEqualTo("ACTIVE");
        // step 8 / BR-005、BR-007、C-005: 返済予定表(回、返済日、元本、利息、支払額)
        List<String> expected = List.of(
                "1 2027-01-04 828760 10000 838760", // 1/3 は日曜で 1/1〜1/3 → 1/4
                "2 2027-02-03 829589 9171 838760",
                "3 2027-03-03 830419 8341 838760",
                "4 2027-04-05 831249 7511 838760", // 4/3 は土曜 → 月曜
                "5 2027-05-06 832081 6679 838760", // 5/3〜5/5 は休業日 → 5/6
                "6 2027-06-03 832913 5847 838760",
                "7 2027-07-05 833746 5014 838760", // 7/3 は土曜 → 月曜
                "8 2027-08-03 834579 4181 838760",
                "9 2027-09-03 835414 3346 838760",
                "10 2027-10-04 836249 2511 838760", // 10/3 は日曜 → 月曜
                "11 2027-11-04 837085 1675 838760", // 11/3 は休業日 → 翌日
                "12 2027-12-03 837916 837 838753"); // 最終回の元本は残りの全額
        assertThat(scheduleOf(result)).containsExactlyElementsOf(expected);
        assertThat(persistedSchedule(READY)).containsExactlyElementsOf(expected);
        // BR-008 / NFR-001: 元本の合計は引き出した額に等しい
        assertThat(persistedPrincipalTotal(READY)).isEqualByComparingTo("10000000");
        // Success postcondition: ドローダウンが実行済み
        assertThat(drawdownRow(READY)).containsExactly("EXECUTED", "2026-12-03 10:00:00");
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-003", "BR-004", "BR-006"}, requirements = {"NFR-001"})
    void a_second_drawdown_adds_the_confirmed_contributions_to_the_same_loan() {
        MvcTestResult opened = open(SECOND, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.loanVersion").asNumber().isEqualTo(1);
        assertThat(number(opened, "$.principalBalance")).isEqualByComparingTo("70000000");

        MvcTestResult result = execute(SECOND, LEAD_USER, 3, 1);

        assertThat(result).hasStatusOk();
        // BR-003: 2回目以降は、同じローンに加える
        assertThat(loanCount(F_SECOND)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id from loan.loan where facility_id = ?", Long.class, F_SECOND))
                .isEqualTo(SECOND_LOAN);
        // BR-004: 応諾 300万、辞退 0円、増額 300万を、それぞれの持分に足す
        assertThat(loanShare(result, A)).isEqualByComparingTo("43000000");
        assertThat(loanShare(result, B)).isEqualByComparingTo("20000000");
        assertThat(loanShare(result, LEAD)).isEqualByComparingTo("13000000");
        // Success postcondition: 元本の残高が、引き出した額の分だけ増える
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("76000000");
        assertThat(loanShares(F_SECOND)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 43_000_000L, B, 20_000_000L, LEAD, 13_000_000L));
        assertThat(result).bodyJson().extractingPath("$.loanVersion").asNumber().isNotEqualTo(1);
        // BR-006: バレット返済。毎回は利息だけ(600万 × 1.5% ÷ 12 = 7,500円)、最終回に元本の全額
        List<String> expected = List.of(
                "1 2027-01-04 0 7500 7500",
                "2 2027-02-03 0 7500 7500",
                "3 2027-03-03 6000000 7500 6007500");
        assertThat(scheduleOf(result)).containsExactlyElementsOf(expected);
        assertThat(persistedSchedule(SECOND)).containsExactlyElementsOf(expected);
    }

    @Test
    @UseCase(id = "UC-018")
    void tells_the_borrower_and_every_participant_that_the_drawdown_was_executed() {
        assertThat(execute(SECOND, LEAD_USER, 3, 1)).hasStatusOk();

        // step 7: 各参加金融機関(辞退した B も)に、ドローダウンについて届く。無効な利用者には届かない
        assertThat(noticedOrganizations(SECOND)).containsExactlyInAnyOrder(A, B, LEAD);
        assertThat(noticeRecipients(SECOND)).contains(A_USER, LEAD_USER, B_MANAGER)
                .doesNotContain(LEAD_RETIRED, OTHER_BANK_USER, BORROWER_USER);
        // step 7(#104): 借り手には、拠出の依頼(UC-017)ではなく返済予定表について届く。借り手の画面(UC-008)は
        // まだないので、お知らせから開くものはない。無効な利用者には届かない
        assertThat(noticedOrganizations("repayment-schedule:" + SECOND)).containsExactly(BORROWER);
        assertThat(jdbc.queryForList("select recipient_id from notification.notice where subject_ref = ?",
                Long.class, "repayment-schedule:" + SECOND)).contains(BORROWER_USER).doesNotContain(BORROWER_RETIRED);
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-007"}, requirements = {"C-005"})
    void keeps_the_due_dates_when_a_holiday_is_registered_after_the_schedule_was_made() {
        assertThat(execute(SECOND, LEAD_USER, 3, 1)).hasStatusOk();

        jdbc.update("insert into shared.holiday (holiday, name) values (date '2027-02-03', 'UC018 後から決まった休日')");

        // C-005: 決めた後で休日が変わっても、決めた返済日は変えない
        assertThat(scheduleOf(open(SECOND, LEAD_USER))).containsExactly(
                "1 2027-01-04 0 7500 7500",
                "2 2027-02-03 0 7500 7500",
                "3 2027-03-03 6000000 7500 6007500");
    }

    @Test
    @UseCase(id = "UC-018")
    void shows_the_loan_share_pie_and_the_schedule_of_an_executed_drawdown_again() {
        assertThat(execute(READY, LEAD_USER, 3, null)).hasStatusOk();

        MvcTestResult reopened = open(READY, LEAD_USER);

        assertThat(reopened).hasStatusOk();
        assertThat(reopened).bodyJson().extractingPath("$.status").asString().isEqualTo("EXECUTED");
        assertThat(number(reopened, "$.principalBalance")).isEqualByComparingTo("10000000");
        assertThat(loanShare(reopened, A)).isEqualByComparingTo("5000000");
        assertThat(scheduleOf(reopened)).hasSize(12);
    }

    // ---------------------------------------------------------------- BR-004: ファシリティの持分を超えない

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-004"})
    void executes_when_a_loan_share_reaches_exactly_the_facility_share() {
        MvcTestResult result = execute(EXACT_SHARE, LEAD_USER, 2, 1);

        assertThat(result).hasStatusOk();
        // A: ローン 800万 + 200万 = ファシリティの持分 1,000万
        assertThat(loanShares(F_EXACT_SHARE)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 10_000_000L, B, 6_000_000L));
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-004"})
    void refuses_when_a_loan_share_would_exceed_the_facility_share_by_one_yen() {
        String before = state(OVER_SHARE, F_OVER_SHARE);

        MvcTestResult result = execute(OVER_SHARE, LEAD_USER, 2, 1);

        // A: ローン 800万 + 2,000,001円 = ファシリティの持分 + 1円
        assertProblem(result, 409, "/problems/business-rule");
        // Failure postcondition: ローンのシェアパイも返済予定表も変わらない
        assertThat(state(OVER_SHARE, F_OVER_SHARE)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- BR-009: 完済したローンへの実行

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-009"})
    void a_paid_off_loan_is_being_repaid_again_after_the_drawdown() {
        MvcTestResult opened = open(ON_COMPLETED, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").isNull();

        MvcTestResult result = execute(ON_COMPLETED, LEAD_USER, 2, 3);

        assertThat(result).hasStatusOk();
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("2000000");
        assertThat(jdbc.queryForObject("select status from loan.loan where facility_id = ?", String.class,
                F_ON_COMPLETED)).isEqualTo("ACTIVE");
        assertThat(loanShares(F_ON_COMPLETED)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 1_000_000L, B, 1_000_000L));
    }

    // ---------------------------------------------------------------- A1: 未確定の回答がある

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-001"})
    void shows_the_participants_whose_answer_is_not_confirmed() {
        MvcTestResult opened = open(UNCONFIRMED, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("UNCONFIRMED_ANSWERS");
        assertThat(contributionField(opened, B, "answer")).isEqualTo("PENDING");
        assertThat(contributionField(opened, B, "confirmedAmount")).isNull();
        // step 2: 合計は確定した拠出額だけ
        assertThat(number(opened, "$.confirmedTotal")).isEqualByComparingTo("3000000");
        assertThat(opened).bodyJson().extractingPath("$.difference").isNull();
        String before = state(UNCONFIRMED, 18306);

        MvcTestResult result = execute(UNCONFIRMED, LEAD_USER, 1, null);

        assertProblem(result, 409, "/problems/business-rule");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.reason").asString().isEqualTo("UNCONFIRMED_ANSWERS");
        json.extractingPath("$.unconfirmedParticipants[*].organizationId").asArray().containsExactly(18001, 18003);
        json.extractingPath("$.unconfirmedParticipants[*].organizationName").asArray()
                .containsExactly("UC018 リード銀行", "UC018 参加行B");
        assertThat(state(UNCONFIRMED, 18306)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-001", "BR-011"})
    void the_requested_amounts_are_not_specified_again_while_an_answer_is_not_confirmed() {
        String before = state(UNCONFIRMED, 18306);

        MvcTestResult result = respecify(UNCONFIRMED, LEAD_USER, 1, Map.of(A, "3000000", B, "3000000", LEAD, "0"));

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(state(UNCONFIRMED, 18306)).isEqualTo(before);
        assertThat(open(UNCONFIRMED, LEAD_USER)).bodyJson().extractingPath("$.respecifiable").isEqualTo(false);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void the_requested_amounts_are_not_specified_again_while_an_answer_is_in_approval() {
        // B の回答の稟議 18481 は承認中(否決も差し戻しもされていない)
        MvcTestResult opened = open(LAST_ANSWER, LEAD_USER);
        assertThat(contributionField(opened, B, "approvalStalled")).isEqualTo(false);
        assertThat(opened).bodyJson().extractingPath("$.respecifiable").isEqualTo(false);
        String before = state(LAST_ANSWER, 18311);

        MvcTestResult result = respecify(LAST_ANSWER, LEAD_USER, 1, Map.of(A, "1000000", B, "2000000"));

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(state(LAST_ANSWER, 18311)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void asks_again_a_participant_whose_answer_was_rejected() {
        decide(LAST_ANSWER_REQUEST, B_MANAGER, "REJECT");

        // A1 step 1、2: B の回答は確定せず、回答の稟議が否決されたので、依頼額を指定し直せる
        MvcTestResult opened = open(LAST_ANSWER, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("UNCONFIRMED_ANSWERS");
        assertThat(contributionField(opened, B, "approvalStalled")).isEqualTo(true);
        assertThat(contributionField(opened, A, "approvalStalled")).isEqualTo(false);
        assertThat(opened).bodyJson().extractingPath("$.respecifiable").isEqualTo(true);

        // A 200万 → 100万、B 100万 → 200万
        MvcTestResult result = respecify(LAST_ANSWER, LEAD_USER, 1, Map.of(A, "1000000", B, "2000000"));

        assertThat(result).hasStatusOk();
        // BR-011 / UC-017 BR-005: 依頼額を変えた参加金融機関は、版が変わり、回答が未回答に戻る
        assertThat(contribution(LAST_ANSWER, A)).containsExactly("1000000", "PENDING", null, "2", null);
        assertThat(contribution(LAST_ANSWER, B)).containsExactly("2000000", "PENDING", null, "2", null);
        // A2 step 4(UC-016 BR-010): 依頼額を変えた参加金融機関に、拠出の依頼が届く
        assertThat(noticedOrganizations(LAST_ANSWER)).containsExactlyInAnyOrder(A, B);
        // 新しい依頼額への回答の稟議はまだないので、止まっていない
        assertThat(contributionField(result, B, "approvalStalled")).isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.respecifiable").isEqualTo(false);
        // B は新しい依頼額に回答し直せる(UC-017)
        MvcTestResult answer = mvc.get().uri("/api/drawdowns/{id}/contribution", LAST_ANSWER)
                .header("X-Acting-User", String.valueOf(B_MANAGER))
                .exchange();
        assertThat(answer).bodyJson().extractingPath("$.requestRevision").asNumber().isEqualTo(2);
        assertThat(answer).bodyJson().extractingPath("$.blockedReason").isNull();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void asks_again_a_participant_whose_answer_was_sent_back() {
        decide(LAST_ANSWER_REQUEST, B_MANAGER, "SEND_BACK");

        MvcTestResult opened = open(LAST_ANSWER, LEAD_USER);
        assertThat(contributionField(opened, B, "approvalStalled")).isEqualTo(true);
        assertThat(opened).bodyJson().extractingPath("$.respecifiable").isEqualTo(true);

        // A 200万 → 250万、B 100万 → 50万
        MvcTestResult result = respecify(LAST_ANSWER, LEAD_USER, 1, Map.of(A, "2500000", B, "500000"));

        assertThat(result).hasStatusOk();
        assertThat(contribution(LAST_ANSWER, B)).containsExactly("500000", "PENDING", null, "2", null);
        assertThat(noticedOrganizations(LAST_ANSWER)).containsExactlyInAnyOrder(A, B);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void the_same_amounts_as_now_change_nothing() {
        decide(LAST_ANSWER_REQUEST, B_MANAGER, "REJECT");
        String before = state(LAST_ANSWER, 18311);

        // BR-011: A の確定 200万と、確定していない B の依頼額 100万(変えない)で 300万
        MvcTestResult result = respecify(LAST_ANSWER, LEAD_USER, 1, Map.of(A, "2000000", B, "1000000"));

        // 今の依頼額と同じ額は変えない扱い: 版は変わらず、回答は戻らず、お知らせも届かない
        assertThat(result).hasStatusOk();
        assertThat(state(LAST_ANSWER, 18311)).isEqualTo(before);
        assertThat(result).bodyJson().extractingPath("$.version").asNumber().isEqualTo(1);
        assertThat(contributionField(result, B, "approvalStalled")).isEqualTo(true);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A1: 未確定の回答がある", businessRules = {"BR-011"})
    void counts_an_unconfirmed_participant_whose_amount_is_not_changed_with_its_requested_amount() {
        decide(LAST_ANSWER_REQUEST, B_MANAGER, "REJECT");
        String before = state(LAST_ANSWER, 18311);

        // A 300万と、変えない B の依頼額 100万で 400万。引き出す額 300万に合わない
        MvcTestResult result = respecify(LAST_ANSWER, LEAD_USER, 1, Map.of(A, "3000000", B, "1000000"));

        assertInvalid(result, "contributions");
        assertThat(state(LAST_ANSWER, 18311)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- A2: 合計が合わず、依頼額を指定し直す

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-001"})
    void shows_the_amount_the_confirmed_total_falls_short_by() {
        MvcTestResult opened = open(SHORT, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("AMOUNT_MISMATCH");
        assertThat(number(opened, "$.confirmedTotal")).isEqualByComparingTo("6000000");
        assertThat(number(opened, "$.difference")).isEqualByComparingTo("-4000000");
        // BR-011: 指定し直すときの、それぞれの拠出の余地
        assertThat(contributionAmount(opened, A, "contributionRoom")).isEqualByComparingTo("5000000");
        assertThat(contributionAmount(opened, B, "contributionRoom")).isEqualByComparingTo("10000000");
        assertThat(contributionAmount(opened, LEAD, "contributionRoom")).isEqualByComparingTo("5000000");
        String before = state(SHORT, F_SHORT);

        MvcTestResult result = execute(SHORT, LEAD_USER, 3, 1);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("AMOUNT_MISMATCH");
        assertThat(number(result, "$.difference")).isEqualByComparingTo("-4000000");
        assertThat(state(SHORT, F_SHORT)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-001"})
    void shows_the_amount_an_increased_answer_exceeds_the_drawdown_by() {
        MvcTestResult opened = open(OVER, LEAD_USER);
        assertThat(number(opened, "$.confirmedTotal")).isEqualByComparingTo("7000000");
        assertThat(number(opened, "$.difference")).isEqualByComparingTo("1000000");

        MvcTestResult result = execute(OVER, LEAD_USER, 2, null);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("AMOUNT_MISMATCH");
        assertThat(number(result, "$.difference")).isEqualByComparingTo("1000000");
        assertThat(persistedSchedule(OVER)).isEmpty();
        assertThat(loanCount(18308)).isZero();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void specifies_the_requested_amounts_again_up_to_the_contribution_room() {
        // A 400万 → 500万(拠出の余地ちょうど)、B 400万 → 300万、リードは 200万のまま(確定 200万)
        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "3000000", LEAD, "2000000"));

        assertThat(result).hasStatusOk();
        // BR-011 / UC-017 BR-005: 依頼額を変えた参加金融機関は、版が変わり、回答が未回答に戻る
        assertThat(contribution(SHORT, A)).containsExactly("5000000", "PENDING", null, "2", null);
        assertThat(contribution(SHORT, B)).containsExactly("3000000", "PENDING", null, "2", null);
        // 依頼額を変えない参加金融機関は、確定した回答のまま
        assertThat(contribution(SHORT, LEAD)).containsExactly("2000000", "ACCEPTED", "2000000", "1", "18484");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.status").asString().isEqualTo("REQUESTED");
        json.extractingPath("$.blockedReason").asString().isEqualTo("UNCONFIRMED_ANSWERS");
        assertThat(contributionField(result, A, "requestRevision")).isEqualTo(2);
        assertThat(contributionField(result, A, "answer")).isEqualTo("PENDING");
        // 参加行 A には、新しい依頼額への回答として見える(UC-017)
        MvcTestResult answer = mvc.get().uri("/api/drawdowns/{id}/contribution", SHORT)
                .header("X-Acting-User", String.valueOf(A_USER))
                .exchange();
        assertThat(answer).bodyJson().extractingPath("$.requestRevision").asNumber().isEqualTo(2);
        assertThat(answer).bodyJson().extractingPath("$.answer").asString().isEqualTo("PENDING");
        assertThat(number(answer, "$.requestedAmount")).isEqualByComparingTo("5000000");
        // A2 step 4: 依頼額を変えた参加金融機関に、拠出の依頼が届く
        assertThat(noticedOrganizations(SHORT)).containsExactlyInAnyOrder(A, B);
        // 実行はしていない
        assertThat(persistedSchedule(SHORT)).isEmpty();
        assertThat(loanShares(F_SHORT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 45_000_000L, B, 20_000_000L, LEAD, 15_000_000L));
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void refuses_a_requested_amount_one_yen_over_the_contribution_room() {
        String before = state(SHORT, F_SHORT);

        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000001", B, "2999999", LEAD, "2000000"));

        // A2 step 3: 満たさない点を示す
        assertInvalid(result, "contributions[18002]");
        assertThat(state(SHORT, F_SHORT)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void counts_a_participant_whose_amount_is_not_changed_with_its_confirmed_amount() {
        // B は依頼額 400万のまま(辞退で確定 0円)。500万 + 0円 + 500万 = 1,000万
        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "4000000", LEAD, "5000000"));

        assertThat(result).hasStatusOk();
        assertThat(contribution(SHORT, B)).containsExactly("4000000", "DECLINED", "0", "1", "18483");
        assertThat(contribution(SHORT, A)).containsExactly("5000000", "PENDING", null, "2", null);
        assertThat(contribution(SHORT, LEAD)).containsExactly("5000000", "PENDING", null, "2", null);
        // 依頼額を変えたリード銀行自身には、拠出の依頼を届けない(UC-016 BR-010 と同じ)
        assertThat(noticedOrganizations(SHORT)).containsExactly(A);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void refuses_when_the_requested_amounts_add_up_to_one_yen_less_than_the_drawdown() {
        String before = state(SHORT, F_SHORT);

        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "2999999", LEAD, "2000000"));

        assertInvalid(result, "contributions");
        assertThat(state(SHORT, F_SHORT)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void refuses_when_the_requested_amounts_add_up_to_one_yen_more_than_the_drawdown() {
        String before = state(SHORT, F_SHORT);

        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "3000001", LEAD, "2000000"));

        assertInvalid(result, "contributions");
        assertThat(state(SHORT, F_SHORT)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void lowers_the_requested_amount_of_a_participant_whose_increase_made_the_total_exceed() {
        // A は増額 400万で確定(依頼 300万のまま)。B 300万 → 200万。400万 + 200万 = 600万
        MvcTestResult result = respecify(OVER, LEAD_USER, 2, Map.of(A, "3000000", B, "2000000"));

        assertThat(result).hasStatusOk();
        assertThat(contribution(OVER, A)).containsExactly("3000000", "INCREASED", "4000000", "1", null);
        assertThat(contribution(OVER, B)).containsExactly("2000000", "PENDING", null, "2", null);
        assertThat(noticedOrganizations(OVER)).containsExactly(B);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void a_participant_asked_again_for_zero_yen_gets_no_request() {
        // B 400万 → 0円、A 500万、リード 500万
        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "0", LEAD, "5000000"));

        assertThat(result).hasStatusOk();
        assertThat(contribution(SHORT, B)).containsExactly("0", "PENDING", null, "2", null);
        // 0円の依頼は届けない(UC-016 BR-010 と同じ)
        assertThat(noticedOrganizations(SHORT)).containsExactly(A);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void refuses_a_missing_fractional_negative_or_unknown_requested_amount() {
        Map<Long, String> amounts = new LinkedHashMap<>();
        amounts.put(B, "1000000.5");
        amounts.put(LEAD, "-1");
        amounts.put(OTHER_BANK, "0");
        // A は入れない

        MvcTestResult result = respecify(SHORT, LEAD_USER, 3, amounts);

        assertInvalid(result, "contributions[18002]", "contributions[18003]", "contributions[18001]",
                "contributions[18004]");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す")
    void refuses_a_participant_given_twice_or_no_list_of_requested_amounts() {
        MvcTestResult twice = mvc.post().uri("/api/drawdowns/{id}/respecification", SHORT)
                .header("X-Acting-User", String.valueOf(LEAD_USER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": 3, "contributions": [
                          {"organizationId": 18002, "requestedAmount": 5000000},
                          {"organizationId": 18002, "requestedAmount": 3000000},
                          {"organizationId": 18001, "requestedAmount": 2000000}]}
                        """)
                .exchange();
        assertProblem(twice, 400, "/problems/invalid-request");

        MvcTestResult none = mvc.post().uri("/api/drawdowns/{id}/respecification", SHORT)
                .header("X-Acting-User", String.valueOf(LEAD_USER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": 3}
                        """)
                .exchange();
        assertThat(none).hasStatus(400);
        assertThat(none).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(contribution(SHORT, A)).containsExactly("4000000", "ACCEPTED", "4000000", "1", "18482");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void the_request_revision_goes_up_to_its_limit_of_999() {
        // B: 版 998 → 999
        MvcTestResult allowed = respecify(REVISIONS, LEAD_USER, 2, Map.of(A, "1000000", B, "2000000"));
        assertThat(allowed).hasStatusOk();
        assertThat(contribution(REVISIONS, B)).containsExactly("2000000", "PENDING", null, "999", null);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-011"})
    void refuses_to_change_a_requested_amount_already_at_revision_999() {
        // A: 版 999
        MvcTestResult refused = respecify(REVISIONS, LEAD_USER, 2, Map.of(A, "2000000", B, "1000000"));

        assertInvalid(refused, "contributions[18002]");
        assertThat(contribution(REVISIONS, A)).containsExactly("1000000", "DECLINED", "0", "999", null);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", businessRules = {"BR-001", "BR-011"})
    void the_requested_amounts_are_not_specified_again_when_the_total_matches() {
        String before = state(READY, F_READY);

        MvcTestResult result = respecify(READY, LEAD_USER, 3, Map.of(A, "6000000", B, "2000000", LEAD, "2000000"));

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(state(READY, F_READY)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- A3、A6、BR-010: 取り消す

    @Test
    @UseCase(id = "UC-018", scenario = "A3: 拠出の合計が合わず、ドローダウンを取り消す", businessRules = {"BR-010"})
    void cancels_a_drawdown_whose_total_does_not_match_and_tells_every_participant() {
        MvcTestResult result = cancel(SHORT, LEAD_USER, 3);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("CANCELLED");
        assertThat(drawdownStatus(SHORT)).isEqualTo("CANCELLED");
        // 辞退した B を含む、各参加金融機関に届く
        assertThat(noticedOrganizations(SHORT)).containsExactlyInAnyOrder(A, B, LEAD);
        assertThat(persistedSchedule(SHORT)).isEmpty();
        assertThat(loanShares(F_SHORT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 45_000_000L, B, 20_000_000L, LEAD, 15_000_000L));
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A6: 担当者が実行せずに取り消す", businessRules = {"BR-010"})
    void cancels_instead_of_executing_and_tells_every_participant() {
        MvcTestResult result = cancel(READY, LEAD_USER, 3);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_CANCELLED");
        assertThat(drawdownStatus(READY)).isEqualTo("CANCELLED");
        assertThat(noticedOrganizations(READY)).containsExactlyInAnyOrder(A, B, LEAD);
        assertThat(loanCount(F_READY)).isZero();
        assertThat(persistedSchedule(READY)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A6: 担当者が実行せずに取り消す", businessRules = {"BR-010"})
    void cancels_a_drawdown_before_its_drawdown_date() {
        assertThat(cancel(TOMORROW, LEAD_USER, 2)).hasStatusOk();

        assertThat(drawdownStatus(TOMORROW)).isEqualTo("CANCELLED");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A6: 担当者が実行せずに取り消す", businessRules = {"BR-010"})
    void an_executed_or_cancelled_drawdown_cannot_be_cancelled() {
        assertProblem(cancel(EXECUTED, LEAD_USER, 4), 409, "/problems/business-rule");
        assertProblem(cancel(CANCELLED, LEAD_USER, 1), 409, "/problems/business-rule");
        assertThat(drawdownStatus(EXECUTED)).isEqualTo("EXECUTED");
        assertThat(noticeRecipients(EXECUTED)).isEmpty();
        assertThat(noticeRecipients(CANCELLED)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-018", businessRules = {"BR-010"})
    void an_executed_or_cancelled_drawdown_cannot_be_executed_or_specified_again() {
        MvcTestResult executed = execute(EXECUTED, LEAD_USER, 4, 1);
        assertProblem(executed, 409, "/problems/business-rule");
        assertThat(executed).bodyJson().extractingPath("$.reason").asString().isEqualTo("DRAWDOWN_EXECUTED");
        MvcTestResult cancelled = execute(CANCELLED, LEAD_USER, 1, 1);
        assertProblem(cancelled, 409, "/problems/business-rule");
        assertThat(cancelled).bodyJson().extractingPath("$.reason").asString().isEqualTo("DRAWDOWN_CANCELLED");
        assertProblem(respecify(CANCELLED, LEAD_USER, 1, Map.of(A, "2000000", B, "2000000", LEAD, "1000000")), 409,
                "/problems/business-rule");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A6: 担当者が実行せずに取り消す", businessRules = {"BR-010"})
    void an_answer_approved_after_the_cancellation_is_not_confirmed() {
        assertThat(cancel(LAST_ANSWER, LEAD_USER, 1)).hasStatusOk();

        decide(LAST_ANSWER_REQUEST, B_MANAGER, "APPROVE");

        assertThat(contribution(LAST_ANSWER, B)).containsExactly("1000000", "PENDING", null, "1",
                String.valueOf(LAST_ANSWER_REQUEST));
        assertThat(answersCompleteNotices(LAST_ANSWER)).isEmpty();
    }

    // ---------------------------------------------------------------- A4、A5、BR-002: 実行日

    @Test
    @UseCase(id = "UC-018", scenario = "A4: 実行日より前", businessRules = {"BR-002"})
    void shows_the_drawdown_date_before_the_day() {
        MvcTestResult opened = open(TOMORROW, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("BEFORE_DRAWDOWN_DATE");
        String before = state(TOMORROW, 18309);

        MvcTestResult result = execute(TOMORROW, LEAD_USER, 2, null);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("BEFORE_DRAWDOWN_DATE");
        assertThat(result).bodyJson().extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-04");
        assertThat(state(TOMORROW, 18309)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A5: 実行日を過ぎた", businessRules = {"BR-002", "BR-010"})
    void refuses_to_execute_after_the_drawdown_date() {
        MvcTestResult opened = open(YESTERDAY, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("PAST_DRAWDOWN_DATE");
        String before = state(YESTERDAY, 18310);

        MvcTestResult result = execute(YESTERDAY, LEAD_USER, 2, null);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("PAST_DRAWDOWN_DATE");
        assertThat(result).bodyJson().extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-02");
        assertProblem(respecify(YESTERDAY, LEAD_USER, 2, Map.of(A, "2000000", B, "0")), 409, "/problems/business-rule");
        assertThat(state(YESTERDAY, 18310)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A5: 実行日を過ぎた", businessRules = {"BR-010"})
    void cancels_a_drawdown_past_its_drawdown_date_and_tells_every_participant() {
        MvcTestResult result = cancel(YESTERDAY, LEAD_USER, 2);

        assertThat(result).hasStatusOk();
        assertThat(drawdownStatus(YESTERDAY)).isEqualTo("CANCELLED");
        assertThat(noticedOrganizations(YESTERDAY)).containsExactlyInAnyOrder(A, B);
    }

    // ---------------------------------------------------------------- A10、BR-002: 実行日が銀行営業日でなくなった

    @Test
    @UseCase(id = "UC-018", scenario = "A10: 実行日が銀行営業日でなくなった", businessRules = {"BR-002"},
            requirements = {"C-005"})
    void executes_when_the_holiday_registered_after_the_request_is_another_day() {
        // 実行日の翌日 2026-12-04 が祝日になっても、実行日 2026-12-03 は銀行営業日のまま
        registerHoliday("2026-12-04");
        assertThat(open(READY, LEAD_USER)).bodyJson().extractingPath("$.blockedReason").isNull();

        assertThat(execute(READY, LEAD_USER, 3, null)).hasStatusOk();
        assertThat(drawdownStatus(READY)).isEqualTo("EXECUTED");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A10: 実行日が銀行営業日でなくなった", businessRules = {"BR-002", "BR-011"},
            requirements = {"C-005"})
    void refuses_to_execute_when_the_drawdown_date_became_a_holiday() {
        String before = state(READY, F_READY);
        registerHoliday("2026-12-03");

        // A10 step 1: 実行日が銀行営業日でないので、実行できず、取り消すだけ
        MvcTestResult opened = open(READY, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString()
                .isEqualTo("DRAWDOWN_DATE_NOT_BUSINESS_DAY");
        assertThat(opened).bodyJson().extractingPath("$.respecifiable").isEqualTo(false);
        MvcTestResult result = execute(READY, LEAD_USER, 3, null);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("DRAWDOWN_DATE_NOT_BUSINESS_DAY");
        assertThat(result).bodyJson().extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-03");
        assertThat(state(READY, F_READY)).isEqualTo(before);
        assertThat(loanCount(F_READY)).isZero();
        // 合計が合わなくても、依頼額は指定し直せない(取り消すだけ)
        String shortBefore = state(SHORT, F_SHORT);
        assertThat(open(SHORT, LEAD_USER)).bodyJson().extractingPath("$.respecifiable").isEqualTo(false);
        assertProblem(respecify(SHORT, LEAD_USER, 3, Map.of(A, "5000000", B, "3000000", LEAD, "2000000")), 409,
                "/problems/business-rule");
        assertThat(state(SHORT, F_SHORT)).isEqualTo(shortBefore);
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A10: 実行日が銀行営業日でなくなった", businessRules = {"BR-002"})
    void a_drawdown_date_that_became_a_holiday_is_only_cancelled_even_before_the_day() {
        registerHoliday("2026-12-04");

        assertThat(open(TOMORROW, LEAD_USER)).bodyJson().extractingPath("$.blockedReason").asString()
                .isEqualTo("DRAWDOWN_DATE_NOT_BUSINESS_DAY");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A10: 実行日が銀行営業日でなくなった", businessRules = {"BR-002", "BR-010"})
    void cancels_a_drawdown_whose_date_became_a_holiday_and_tells_every_participant() {
        registerHoliday("2026-12-03");

        // A10 step 2、3
        MvcTestResult result = cancel(READY, LEAD_USER, 3);

        assertThat(result).hasStatusOk();
        assertThat(drawdownStatus(READY)).isEqualTo("CANCELLED");
        assertThat(noticedOrganizations(READY)).containsExactlyInAnyOrder(A, B, LEAD);
    }

    // ---------------------------------------------------------------- A9、BR-005: 返済予定表を作れない

    @Test
    @UseCase(id = "UC-018", scenario = "A9: 返済予定表を作れない", businessRules = {"BR-005"})
    void refuses_to_execute_when_the_principal_would_run_out_before_the_last_installment() {
        // 10万円を 0% で 600回: 毎回 167円(10万 ÷ 600 の切り上げ)では、599回で 100,033円になり元本を超える
        MvcTestResult opened = open(NO_SCHEDULE, LEAD_USER);
        assertThat(opened).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("SCHEDULE_NOT_POSSIBLE");
        String before = state(NO_SCHEDULE, F_NO_SCHEDULE);

        MvcTestResult result = execute(NO_SCHEDULE, LEAD_USER, 2, null);

        // A9 step 1: ローンも返済予定表も変えない
        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("SCHEDULE_NOT_POSSIBLE");
        assertThat(state(NO_SCHEDULE, F_NO_SCHEDULE)).isEqualTo(before);
        assertThat(loanCount(F_NO_SCHEDULE)).isZero();
        assertThat(persistedSchedule(NO_SCHEDULE)).isEmpty();
    }

    // ---------------------------------------------------------------- A7、NFR-003: 別の操作

    @Test
    @UseCase(id = "UC-018", scenario = "A7: 実行の間に別の操作がローンを変えた", requirements = {"NFR-003"})
    void refuses_when_the_drawdown_changed_after_it_was_shown() {
        String before = state(READY, F_READY);

        assertProblem(execute(READY, LEAD_USER, 2, null), 409, "/problems/concurrent-change");
        assertProblem(cancel(READY, LEAD_USER, 2), 409, "/problems/concurrent-change");
        assertProblem(respecify(SHORT, LEAD_USER, 2, Map.of(A, "5000000", B, "3000000", LEAD, "2000000")), 409,
                "/problems/concurrent-change");

        assertThat(state(READY, F_READY)).isEqualTo(before);
        assertThat(contribution(SHORT, A)).containsExactly("4000000", "ACCEPTED", "4000000", "1", "18482");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A7: 実行の間に別の操作がローンを変えた", requirements = {"NFR-003"})
    void refuses_when_the_loan_changed_after_it_was_shown() {
        String before = state(SECOND, F_SECOND);

        // 示したときのローンの版が 0 だった / ローンがなかった
        assertProblem(execute(SECOND, LEAD_USER, 3, 0), 409, "/problems/concurrent-change");
        assertProblem(execute(SECOND, LEAD_USER, 3, null), 409, "/problems/concurrent-change");
        // ローンがなかったのに、あったとして実行した
        assertProblem(execute(READY, LEAD_USER, 3, 0), 409, "/problems/concurrent-change");

        assertThat(state(SECOND, F_SECOND)).isEqualTo(before);
        assertThat(loanCount(F_READY)).isZero();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A7: 実行の間に別の操作がローンを変えた", requirements = {"NFR-003"})
    void an_answer_confirmed_after_the_drawdown_was_shown_makes_the_lead_look_again() {
        MvcTestResult shown = open(LAST_ANSWER, LEAD_USER);
        assertThat(shown).bodyJson().extractingPath("$.version").asNumber().isEqualTo(1);
        assertThat(shown).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("UNCONFIRMED_ANSWERS");
        // 別の操作: 参加行 B の回答の稟議が承認され、回答がそろう(UC-017 BR-003。リード銀行にお知らせが届く)
        decide(LAST_ANSWER_REQUEST, B_MANAGER, "APPROVE");
        assertThat(answersCompleteNotices(LAST_ANSWER)).contains(LEAD_USER);

        assertProblem(execute(LAST_ANSWER, LEAD_USER, 1, null), 409, "/problems/concurrent-change");
        assertThat(persistedSchedule(LAST_ANSWER)).isEmpty();
        assertThat(loanCount(18311)).isZero();

        // A7 step 2: step 2 に戻り、示し直したドローダウンを実行する
        MvcTestResult again = open(LAST_ANSWER, LEAD_USER);
        assertThat(again).bodyJson().extractingPath("$.blockedReason").isNull();
        assertThat(number(again, "$.confirmedTotal")).isEqualByComparingTo("3000000");
        int version = JsonPath.read(content(again), "$.version");
        MvcTestResult executed = execute(LAST_ANSWER, LEAD_USER, version, null);
        assertThat(executed).hasStatusOk();
        assertThat(loanShares(18311)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 2_000_000L, B, 1_000_000L));
    }

    /**
     * 確かめた後、記録するまでの間に、別の操作がローンを変えた場合(A7)。返済予定表の書き込みのトリガーで、ローンの版を
     * 進める。テストのトランザクションの外で動かす。
     */
    @Test
    @UseCase(id = "UC-018", scenario = "A7: 実行の間に別の操作がローンを変えた", requirements = {"NFR-002", "NFR-003"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leaves_the_loan_and_the_schedule_unchanged_when_another_operation_changes_the_loan_meanwhile() {
        String before = state(RACE, F_RACE);
        jdbc.execute("""
                create or replace function loan.uc018_race() returns trigger language plpgsql as $$
                begin
                  if new.drawdown_id = 18412 then
                    update loan.loan set version = version + 1 where facility_id = 18312;
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc018_race before insert on loan.repayment_schedule_item"
                + " for each row execute function loan.uc018_race()");
        try {
            MvcTestResult result = execute(RACE, LEAD_USER, 2, 1);

            // A7 step 1: ローンも返済予定表も変えず、ローンが別の操作で変わったことを示す
            assertProblem(result, 409, "/problems/concurrent-change");
            assertThat(state(RACE, F_RACE)).isEqualTo(before);
        } finally {
            jdbc.execute("drop trigger if exists uc018_race on loan.repayment_schedule_item");
            jdbc.execute("drop function if exists loan.uc018_race()");
        }
    }

    /**
     * 初回の実行の間に、別の操作が同じファシリティのローンを作った場合(BR-003、A7)。返済予定表の書き込みのトリガーで、
     * ローンを先に作る。テストのトランザクションの外で動かす。
     */
    @Test
    @UseCase(id = "UC-018", scenario = "A7: 実行の間に別の操作がローンを変えた", businessRules = {"BR-003"},
            requirements = {"NFR-002", "NFR-003"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void keeps_one_loan_per_facility_when_another_operation_makes_it_first() {
        String before = state(RACE_FIRST, F_RACE_FIRST);
        jdbc.execute("""
                create or replace function loan.uc018_race_first() returns trigger language plpgsql as $$
                begin
                  if new.drawdown_id = 18413 then
                    insert into loan.loan (facility_id, status) values (18313, 'DRAFT') on conflict do nothing;
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc018_race_first before insert on loan.repayment_schedule_item"
                + " for each row execute function loan.uc018_race_first()");
        try {
            MvcTestResult result = execute(RACE_FIRST, LEAD_USER, 2, null);

            assertProblem(result, 409, "/problems/concurrent-change");
            assertThat(state(RACE_FIRST, F_RACE_FIRST)).isEqualTo(before);
            assertThat(loanCount(F_RACE_FIRST)).isZero();
        } finally {
            jdbc.execute("drop trigger if exists uc018_race_first on loan.repayment_schedule_item");
            jdbc.execute("drop function if exists loan.uc018_race_first()");
        }
    }

    // ---------------------------------------------------------------- A8: 実行をやめる

    @Test
    @UseCase(id = "UC-018", scenario = "A8: 担当者が実行をやめる")
    void showing_the_execution_changes_nothing() {
        String before = state(READY, F_READY);

        assertThat(open(READY, LEAD_USER)).hasStatusOk();
        assertThat(open(SHORT, LEAD_USER)).hasStatusOk();

        assertThat(state(READY, F_READY)).isEqualTo(before);
        assertThat(noticeRecipients(SHORT)).isEmpty();
    }

    // ---------------------------------------------------------------- 前提条件、NFR-007

    @Test
    @UseCase(id = "UC-018", scenario = "Preconditions", requirements = {"NFR-007"})
    void only_the_lead_bank_of_the_facility_sees_the_drawdown() {
        String before = state(READY, F_READY);
        for (long user : List.of(OTHER_BANK_USER, A_USER, BORROWER_USER)) {
            assertProblem(open(READY, user), 404, "/problems/not-found");
            assertProblem(execute(READY, user, 3, null), 404, "/problems/not-found");
            assertProblem(cancel(READY, user, 3), 404, "/problems/not-found");
            assertProblem(respecify(SHORT, user, 3, Map.of(A, "5000000", B, "3000000", LEAD, "2000000")), 404,
                    "/problems/not-found");
        }
        assertThat(state(READY, F_READY)).isEqualTo(before);
        assertThat(noticeRecipients(SHORT)).isEmpty();
    }

    @Test
    @UseCase(id = "UC-018", scenario = "Preconditions", requirements = {"NFR-007"})
    void a_drawdown_that_does_not_exist_is_not_found() {
        assertProblem(open(NO_SUCH_DRAWDOWN, LEAD_USER), 404, "/problems/not-found");
        assertProblem(execute(NO_SUCH_DRAWDOWN, LEAD_USER, 0, null), 404, "/problems/not-found");
        assertProblem(cancel(NO_SUCH_DRAWDOWN, LEAD_USER, 0), 404, "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-018", scenario = "Preconditions")
    void a_user_who_is_not_a_business_user_cannot_execute() {
        String before = state(READY, F_READY);

        assertProblem(open(READY, LEAD_ADMIN), 403, "/problems/forbidden");
        assertProblem(execute(READY, LEAD_ADMIN, 3, null), 403, "/problems/forbidden");
        assertProblem(cancel(READY, LEAD_ADMIN, 3), 403, "/problems/forbidden");
        assertProblem(respecify(SHORT, LEAD_ADMIN, 3, Map.of(A, "5000000", B, "3000000", LEAD, "2000000")), 403,
                "/problems/forbidden");

        assertThat(state(READY, F_READY)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- NFR-002: 原子性

    /**
     * ローンと返済予定表を記録した後、お知らせの書き込みで失敗させ、何も残らないことを確かめる。
     * テストのトランザクションの外で動かす(本番と同じく、サービスのトランザクションがロールバックする)。
     */
    @Test
    @UseCase(id = "UC-018", requirements = {"NFR-002"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leaves_no_loan_schedule_or_status_change_when_delivering_the_notices_fails() {
        String before = state(ATOMIC, F_ATOMIC);
        failNoticesOn(ATOMIC);
        try {
            MvcTestResult executed = execute(ATOMIC, LEAD_USER, 2, null);
            // 例外はアプリの例外ハンドラで扱わず、サーブレットのコンテナまで届く(500)
            assertThat(executed.getUnresolvedException()).isNotNull();
            assertThat(state(ATOMIC, F_ATOMIC)).isEqualTo(before);
            assertThat(loanCount(F_ATOMIC)).isZero();

            MvcTestResult cancelled = cancel(ATOMIC, LEAD_USER, 2);
            assertThat(cancelled.getUnresolvedException()).isNotNull();
            assertThat(state(ATOMIC, F_ATOMIC)).isEqualTo(before);
        } finally {
            stopFailingNotices();
        }
    }

    @Test
    @UseCase(id = "UC-018", scenario = "A2: 拠出の合計が合わず、依頼額を指定し直す", requirements = {"NFR-002"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leaves_the_requested_amounts_unchanged_when_delivering_the_request_fails() {
        String before = state(ATOMIC_SHORT, 18315);
        failNoticesOn(ATOMIC_SHORT);
        try {
            MvcTestResult result = respecify(ATOMIC_SHORT, LEAD_USER, 2, Map.of(A, "2000000", B, "1000000"));

            assertThat(result.getUnresolvedException()).isNotNull();
            assertThat(state(ATOMIC_SHORT, 18315)).isEqualTo(before);
        } finally {
            stopFailingNotices();
        }
    }

    // ---------------------------------------------------------------- helpers

    private MvcTestResult open(long drawdownId, long userId) {
        return mvc.get().uri("/api/drawdowns/{id}/execution", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult execute(long drawdownId, long userId, int version, Integer loanVersion) {
        return mvc.post().uri("/api/drawdowns/{id}/execution", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": %d, "loanVersion": %s}
                        """.formatted(version, loanVersion))
                .exchange();
    }

    private MvcTestResult cancel(long drawdownId, long userId, int version) {
        return mvc.post().uri("/api/drawdowns/{id}/cancellation", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": %d}
                        """.formatted(version))
                .exchange();
    }

    private MvcTestResult respecify(long drawdownId, long userId, int version, Map<Long, String> amounts) {
        List<String> items = new ArrayList<>();
        amounts.forEach((organizationId, amount) -> items.add(
                "{\"organizationId\": %d, \"requestedAmount\": %s}".formatted(organizationId, amount)));
        return mvc.post().uri("/api/drawdowns/{id}/respecification", drawdownId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": %d, "contributions": [%s]}
                        """.formatted(version, String.join(", ", items)))
                .exchange();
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

    private void failNoticesOn(long drawdownId) {
        jdbc.execute("""
                create or replace function notification.uc018_fail_notice() returns trigger language plpgsql as $$
                begin
                  if new.subject_ref = 'drawdown:%d' then
                    raise exception 'injected failure for UC-018 NFR-002';
                  end if;
                  return new;
                end $$
                """.formatted(drawdownId));
        jdbc.execute("create trigger uc018_fail_notice before insert on notification.notice"
                + " for each row execute function notification.uc018_fail_notice()");
    }

    private void stopFailingNotices() {
        jdbc.execute("drop trigger if exists uc018_fail_notice on notification.notice");
        jdbc.execute("drop function if exists notification.uc018_fail_notice()");
    }

    private static String content(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BigDecimal number(MvcTestResult result, String path) {
        return new BigDecimal(JsonPath.read(content(result), path).toString());
    }

    private static Object contributionField(MvcTestResult result, long organizationId, String field) {
        List<Object> values = JsonPath.read(content(result),
                "$.contributions[?(@.organizationId == %d)].%s".formatted(organizationId, field));
        assertThat(values).hasSize(1);
        return values.getFirst();
    }

    private static BigDecimal contributionAmount(MvcTestResult result, long organizationId, String field) {
        return new BigDecimal(contributionField(result, organizationId, field).toString());
    }

    private static BigDecimal loanShare(MvcTestResult result, long organizationId) {
        List<Object> values = JsonPath.read(content(result),
                "$.loanShares[?(@.organizationId == %d)].amount".formatted(organizationId));
        assertThat(values).hasSize(1);
        return new BigDecimal(values.getFirst().toString());
    }

    /** 返済予定表の各回を「回 返済日 元本 利息 支払額」で。 */
    private static List<String> scheduleOf(MvcTestResult result) {
        List<Map<String, Object>> rows = JsonPath.read(content(result), "$.schedule");
        return rows.stream().map(row -> row.get("installmentNo") + " " + row.get("dueDate") + " "
                + new BigDecimal(row.get("principal").toString()).toPlainString() + " "
                + new BigDecimal(row.get("interest").toString()).toPlainString() + " "
                + new BigDecimal(row.get("payment").toString()).toPlainString()).toList();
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
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().hasSize(fields.length);
    }

    /** 記録された返済予定表の各回を「回 返済日 元本 利息 支払額」で。 */
    private List<String> persistedSchedule(long drawdownId) {
        return jdbc.query("""
                select installment_no, due_date, principal, interest from loan.repayment_schedule_item
                where drawdown_id = ? order by installment_no
                """, (rs, n) -> rs.getInt(1) + " " + rs.getDate(2).toLocalDate() + " "
                + rs.getBigDecimal(3).toPlainString() + " " + rs.getBigDecimal(4).toPlainString() + " "
                + rs.getBigDecimal(3).add(rs.getBigDecimal(4)).toPlainString(), drawdownId);
    }

    private BigDecimal persistedPrincipalTotal(long drawdownId) {
        return jdbc.queryForObject("select sum(principal) from loan.repayment_schedule_item where drawdown_id = ?",
                BigDecimal.class, drawdownId);
    }

    private String loanStatus(long facilityId) {
        return jdbc.queryForObject("select status from loan.loan where facility_id = ?", String.class, facilityId);
    }

    /** UC-002: 依頼の後に、祝日が登録された。 */
    private void registerHoliday(String date) {
        jdbc.update("insert into shared.holiday (holiday, name) values (?::date, 'UC018 後から決まった休日')", date);
    }

    private int loanCount(long facilityId) {
        return jdbc.queryForObject("select count(*) from loan.loan where facility_id = ?", Integer.class, facilityId);
    }

    private Map<Long, Long> loanShares(long facilityId) {
        Map<Long, Long> shares = new LinkedHashMap<>();
        jdbc.query("""
                select s.organization_id, s.amount from loan.loan_share s join loan.loan l on l.id = s.loan_id
                where l.facility_id = ?
                """, rs -> {
            shares.put(rs.getLong(1), rs.getLong(2));
        }, facilityId);
        return shares;
    }

    /** 状態、実行した日時。 */
    private List<String> drawdownRow(long drawdownId) {
        return jdbc.queryForObject("select status, to_char(executed_at, 'YYYY-MM-DD HH24:MI:SS') from loan.drawdown"
                + " where id = ?", (rs, n) -> java.util.Arrays.asList(rs.getString(1), rs.getString(2)), drawdownId);
    }

    private String drawdownStatus(long drawdownId) {
        return jdbc.queryForObject("select status from loan.drawdown where id = ?", String.class, drawdownId);
    }

    /** 依頼額、回答、確定した拠出額、依頼額の版、回答の稟議。 */
    private List<String> contribution(long drawdownId, long organizationId) {
        return jdbc.queryForObject("""
                select requested_amount, answer, answered_amount, request_revision, approval_request_id
                from loan.drawdown_contribution where drawdown_id = ? and organization_id = ?
                """, (rs, n) -> java.util.Arrays.asList(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5)), drawdownId, organizationId);
    }

    /**
     * Failure postcondition を比べるための、ドローダウン・拠出・ローン・ローンのシェアパイ・返済予定表・お知らせの記録。
     */
    private String state(long drawdownId, long facilityId) {
        return String.join("\n",
                jdbc.queryForObject("select status || ' ' || version || ' ' || coalesce(executed_at::text, '-')"
                        + " from loan.drawdown where id = ?", String.class, drawdownId),
                String.join(";", jdbc.queryForList("""
                        select organization_id || ' ' || requested_amount || ' ' || answer || ' '
                               || coalesce(answered_amount::text, '-') || ' ' || request_revision || ' '
                               || coalesce(approval_request_id::text, '-')
                        from loan.drawdown_contribution where drawdown_id = ? order by organization_id
                        """, String.class, drawdownId)),
                String.join(";", jdbc.queryForList("""
                        select l.id || ' ' || l.status || ' ' || l.version from loan.loan l where l.facility_id = ?
                        """, String.class, facilityId)),
                loanShares(facilityId).toString(),
                String.join(";", persistedSchedule(drawdownId)),
                noticeRecipients(drawdownId).toString());
    }

    /** ドローダウンについてのお知らせ(実行・取り消し・拠出の依頼)を受け取った利用者。 */
    private List<Long> noticeRecipients(long drawdownId) {
        return jdbc.queryForList("select recipient_id from notification.notice where subject_ref = ? order by id",
                Long.class, "drawdown:" + drawdownId);
    }

    /** ドローダウンについてのお知らせを受け取った利用者の、利用組織(重複なし)。 */
    private List<Long> noticedOrganizations(long drawdownId) {
        return noticedOrganizations("drawdown:" + drawdownId);
    }

    /** お知らせを受け取った利用者の、利用組織(重複なし)。 */
    private List<Long> noticedOrganizations(String subjectRef) {
        return jdbc.queryForList("""
                select distinct u.organization_id from notification.notice n
                join organization.app_user u on u.id = n.recipient_id
                where n.subject_ref = ?
                """, Long.class, subjectRef);
    }

    /** UC-017 BR-003: 回答がそろったお知らせ(ドローダウンの実行の画面に移る)を受け取った利用者。 */
    private List<Long> answersCompleteNotices(long drawdownId) {
        return jdbc.queryForList("select recipient_id from notification.notice where subject_ref = ?", Long.class,
                "drawdown-execution:" + drawdownId);
    }
}
