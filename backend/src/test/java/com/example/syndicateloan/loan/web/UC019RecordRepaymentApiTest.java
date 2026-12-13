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
 * UC-019 返済の入金を記録する: API の層のテスト(この use case の結合層)。
 *
 * <ul>
 *   <li>コントローラ → サービス → jOOQ → Testcontainers の PostgreSQL。何もモックしない。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc019_record_repayment.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。別の操作の割り込みと原子性(NFR-002)の
 *       テストだけは、本番と同じくサービスのトランザクションで動かし、専用のローンを使う。</li>
 *   <li>業務の「今日」は 2026-12-03(木、日本時間)に固定する。</li>
 *   <li>配分の期待値は、UC-016 BR-005 の方法で、正確な値(額 × 持分 ÷ 持分の合計)から別に計算した値。本シナリオの
 *       ローンは Share Pie の数値例②の後(docs/brief/05-share-pie-examples.md の EX-21、EX-23)。</li>
 *   <li>拒否の文言は仕様が定めていないので検証しない。Problem Details の type と、画面が示す値(理由、行の額、返済日の
 *       古い入金のない行)、直すべき項目(field)を検証する。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC019RecordRepaymentApiTest.Config.class)
class UC019RecordRepaymentApiTest {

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

    // テストデータ(R__uc019_record_repayment.sql)
    private static final long LEAD = 19001;
    private static final long A = 19002;
    private static final long B = 19003;
    private static final long LEAD_USER = 19101;
    private static final long LEAD_USER2 = 19102;
    private static final long LEAD_ADMIN = 19104; // 業務ユーザーではない
    private static final long A_USER = 19111; // 参加行。リード銀行ではない
    private static final long OTHER_BANK_USER = 19131; // ファシリティに参加していない
    private static final long BORROWER_USER = 19141;

    /** 返済中、版 2。A 4,900万 / B 1,500万 / リード 1,600万。ドローダウン 19401 は 2026-10-05 実行。 */
    private static final long MAIN = 19301;
    /** 1回目 2026-11-05: 元本 20,000,000 円、利息 1,000,001 円。 */
    private static final long MAIN_1 = 19441;
    /** 返済中、版 1。A 300万 / B 200万。 */
    private static final long ORDER = 19302;
    /** ドローダウン 19402: 1回目 2026-09-03(元本 100万、利息 3,000)、2回目 2026-10-05(100万、2,000)、3回目 2026-11-04。 */
    private static final long ORDER_D1_1 = 19443;
    private static final long ORDER_D1_2 = 19444;
    private static final long ORDER_D1_3 = 19445;
    /** ドローダウン 19403: 1回目 2026-08-03(記録済み)、2回目 2026-09-04(元本 200万、利息 2,000)。 */
    private static final long ORDER_D2_PAID = 19446;
    private static final long ORDER_D2_2 = 19447;
    /** 返済中、版 1。A 90万 / B 60万。 */
    private static final long DUE = 19303;
    /** ドローダウン 19404 の最後の行。返済日は今日 2026-12-03。元本 100万、利息 1,000。 */
    private static final long DUE_TODAY = 19450;
    /** ドローダウン 19405 の1回目。返済日は明日 2026-12-04。利息 500。 */
    private static final long DUE_TOMORROW = 19451;
    /** 返済中、版 3。A 300,001円 / B 200,000円。最後の入金のない行 19455(元本 500,001、利息 100)。 */
    private static final long COMPLETE = 19304;
    private static final long COMPLETE_LAST = 19455;
    /** 遅延中、版 2。A 180万 / B 120万。 */
    private static final long OVERDUE = 19305;
    /** 2回目 2026-10-05(元本 100万、利息 2,000)、3回目 2026-11-04(100万、1,500)、4回目 2026-12-03(今日)。 */
    private static final long OVERDUE_2 = 19457;
    private static final long OVERDUE_3 = 19458;
    /** トランザクションの外で動かすテスト用。返済中、版 1。A 60万 / B 40万。行は元本 100万、利息 1,000。 */
    private static final long RACE = 19307;
    private static final long RACE_ITEM = 19460;
    private static final long RACE_SAME = 19308;
    private static final long RACE_SAME_ITEM = 19461;
    private static final long ATOMIC = 19309;
    private static final long ATOMIC_ITEM = 19462;
    /** ローンがない(ドローダウンを実行していない)ファシリティ。 */
    private static final long NO_LOAN = 19310;
    /** 返済日が来た行がない(1回目は明日 2026-12-04)。返済中、版 1。 */
    private static final long NOT_YET = 19311;
    private static final long NO_SUCH_FACILITY = 19499;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-008"})
    void shows_the_due_rows_and_the_loan_share_pie() {
        MvcTestResult result = open(MAIN, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.facilityId").asNumber().isEqualTo(19301);
        json.extractingPath("$.dealId").asNumber().isEqualTo(19201);
        json.extractingPath("$.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.today").asString().isEqualTo("2026-12-03");
        json.extractingPath("$.loanStatus").asString().isEqualTo("ACTIVE");
        json.extractingPath("$.loanVersion").asNumber().isEqualTo(2);
        assertThat(loanShare(result, "$", A)).isEqualByComparingTo("49000000");
        assertThat(loanShare(result, "$", B)).isEqualByComparingTo("15000000");
        assertThat(loanShare(result, "$", LEAD)).isEqualByComparingTo("16000000");
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("80000000");
        // step 2: 返済日が今日以前で入金のない行。2回目(2026-12-07)は返済日が来ていない
        assertThat(items(result, "$")).containsExactly(MAIN_1);
        json.extractingPath("$.items[0].drawdownId").asNumber().isEqualTo(19401);
        json.extractingPath("$.items[0].drawdownDate").asString().isEqualTo("2026-10-05");
        json.extractingPath("$.items[0].installmentNo").asNumber().isEqualTo(1);
        json.extractingPath("$.items[0].dueDate").asString().isEqualTo("2026-11-05");
        assertThat(number(result, "$.items[0].principal")).isEqualByComparingTo("20000000");
        assertThat(number(result, "$.items[0].interest")).isEqualByComparingTo("1000001");
        assertThat(number(result, "$.items[0].payment")).isEqualByComparingTo("21000001");
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-001", "BR-003", "BR-004", "BR-005", "BR-007"},
            requirements = {"NFR-001", "NFR-009"})
    void records_the_repayment_and_apportions_its_principal_and_interest_by_the_loan_share_pie() {
        MvcTestResult result = record(MAIN, LEAD_USER, 2, MAIN_1, "2026-12-03", "21000001");

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.repayment.repaymentId").isNotNull();
        json.extractingPath("$.repayment.scheduleItemId").asNumber().isEqualTo(19441);
        json.extractingPath("$.repayment.drawdownId").asNumber().isEqualTo(19401);
        json.extractingPath("$.repayment.installmentNo").asNumber().isEqualTo(1);
        json.extractingPath("$.repayment.dueDate").asString().isEqualTo("2026-11-05");
        json.extractingPath("$.repayment.receivedOn").asString().isEqualTo("2026-12-03");
        assertThat(number(result, "$.repayment.principal")).isEqualByComparingTo("20000000");
        assertThat(number(result, "$.repayment.interest")).isEqualByComparingTo("1000001");
        // BR-007: 記録した担当者と日時
        json.extractingPath("$.repayment.recordedBy").asNumber().isEqualTo(19101);
        json.extractingPath("$.repayment.recordedAt").asString().isEqualTo("2026-12-03T10:00:00");
        // step 6、step 9 / BR-004: 入金時点のローンのシェアパイ(A 4,900万 / B 1,500万 / リード 1,600万)で按分する。
        // ファシリティのシェアパイ(50% / 30% / 20%)なら元本は A 1,000万 / B 600万 / リード 400万になる(EX-22)
        assertThat(distributions(result)).containsExactly(
                "19001 UC019 リード銀行 4000000 200000",
                "19002 UC019 参加行A 12250000 612501",
                "19003 UC019 参加行B 3750000 187500");
        // step 9 / BR-005: 元本の配分だけをローンの持分から引く(利息の配分では減らない)
        assertThat(loanShare(result, "$.recording", A)).isEqualByComparingTo("36750000");
        assertThat(loanShare(result, "$.recording", B)).isEqualByComparingTo("11250000");
        assertThat(loanShare(result, "$.recording", LEAD)).isEqualByComparingTo("12000000");
        assertThat(number(result, "$.recording.principalBalance")).isEqualByComparingTo("60000000");
        // step 8 / BR-006: 2回目の行が残るので返済中のまま
        json.extractingPath("$.recording.loanStatus").asString().isEqualTo("ACTIVE");
        json.extractingPath("$.recording.loanVersion").asNumber().isEqualTo(3);
        assertThat(items(result, "$.recording")).isEmpty();

        // Success Postconditions: 記録された入金と配分、ローン
        assertThat(repayments(MAIN)).containsExactly("19441 2026-12-03 20000000 1000001 19101 2026-12-03 10:00:00");
        assertThat(persistedDistributions(MAIN_1)).containsExactly(
                "19001 4000000 200000", "19002 12250000 612501", "19003 3750000 187500");
        // NFR-001: 元本の配分の合計は行の元本に、利息の配分の合計は行の利息に、1円の差もなく等しい
        assertThat(jdbc.queryForObject("""
                select sum(d.principal) || ' ' || sum(d.interest) from loan.repayment_distribution d
                join loan.repayment r on r.id = d.repayment_id where r.schedule_item_id = ?
                """, String.class, MAIN_1)).isEqualTo("20000000 1000001");
        assertThat(loanShares(MAIN)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 36_750_000L, B, 11_250_000L, LEAD, 12_000_000L));
        assertThat(loanRow(MAIN)).isEqualTo("ACTIVE 3");
    }

    // ---------------------------------------------------------------- A1: 記録する行がない

    @Test
    @UseCase(id = "UC-019", scenario = "A1: 記録する行がない", businessRules = {"BR-008"})
    void shows_no_row_when_no_row_is_due_and_unpaid() {
        MvcTestResult notYet = open(NOT_YET, LEAD_USER);

        assertThat(notYet).hasStatusOk();
        assertThat(items(notYet, "$")).isEmpty();
        assertThat(notYet).bodyJson().extractingPath("$.loanStatus").asString().isEqualTo("ACTIVE");
        assertThat(number(notYet, "$.principalBalance")).isEqualByComparingTo("500000");
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A1: 記録する行がない")
    void shows_no_row_and_no_loan_before_the_first_drawdown() {
        MvcTestResult result = open(NO_LOAN, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.items").asArray().isEmpty();
        json.extractingPath("$.loanStatus").isNull();
        json.extractingPath("$.loanVersion").isNull();
        json.extractingPath("$.loanShares").asArray().isEmpty();
        assertThat(number(result, "$.principalBalance")).isEqualByComparingTo("0");
    }

    // ---------------------------------------------------------------- A2、BR-001: 入金額

    @Test
    @UseCase(id = "UC-019", scenario = "A2: 入金額が行の額と違う", businessRules = {"BR-001"},
            requirements = {"NFR-002"})
    void refuses_an_amount_one_yen_short_or_over_the_row_and_shows_the_row_amount() {
        String before = state(MAIN);

        for (String amount : List.of("21000000", "21000002", "20000000", "1000001", "0")) {
            MvcTestResult result = record(MAIN, LEAD_USER, 2, MAIN_1, "2026-12-03", amount);

            assertProblem(result, 409, "/problems/business-rule");
            var json = assertThat(result).bodyJson();
            json.extractingPath("$.reason").asString().isEqualTo("AMOUNT_MISMATCH");
            json.extractingPath("$.scheduleItem.scheduleItemId").asNumber().isEqualTo(19441);
            assertThat(number(result, "$.scheduleItem.payment")).isEqualByComparingTo("21000001");
            assertThat(number(result, "$.scheduleItem.principal")).isEqualByComparingTo("20000000");
            assertThat(number(result, "$.scheduleItem.interest")).isEqualByComparingTo("1000001");
        }

        // Failure Postconditions
        assertThat(state(MAIN)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- A3、BR-003: 入金日

    @Test
    @UseCase(id = "UC-019", scenario = "A3: 入金日が正しくない", businessRules = {"BR-003"})
    void refuses_a_receipt_tomorrow() {
        String before = state(MAIN);

        assertInvalid(record(MAIN, LEAD_USER, 2, MAIN_1, "2026-12-04", "21000001"), "receivedOn");

        assertThat(state(MAIN)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A3: 入金日が正しくない", businessRules = {"BR-003"})
    void refuses_a_receipt_the_day_before_the_due_date_and_records_one_on_the_due_date() {
        String before = state(MAIN);

        // 行の返済日は 2026-11-05(ドローダウンの実行日 2026-10-05 より後)
        MvcTestResult dayBefore = record(MAIN, LEAD_USER, 2, MAIN_1, "2026-11-04", "21000001");
        assertInvalid(dayBefore, "receivedOn");
        // A3 step 1: 満たさない条件として、選んだ行の返済日を示す
        assertThat(dayBefore).bodyJson().extractingPath("$.errors[0].message").asString().contains("2026-11-05");
        assertThat(state(MAIN)).isEqualTo(before);

        // A3 step 2: step 3 に戻り、入金日を直して記録する
        assertThat(record(MAIN, LEAD_USER, 2, MAIN_1, "2026-11-05", "21000001")).hasStatusOk();
        assertThat(repayments(MAIN)).containsExactly("19441 2026-11-05 20000000 1000001 19101 2026-12-03 10:00:00");
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A3: 入金日が正しくない")
    void refuses_empty_or_malformed_fields() {
        String before = state(MAIN);

        assertInvalid(mvc.post().uri("/api/facilities/{id}/repayment", MAIN)
                .header("X-Acting-User", String.valueOf(LEAD_USER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loanVersion": 2}
                        """)
                .exchange(), "scheduleItemId", "receivedOn", "amount");
        assertInvalid(record(MAIN, LEAD_USER, 2, MAIN_1, "2026-12-03", "21000001.5"), "amount");
        assertInvalid(record(MAIN, LEAD_USER, 2, MAIN_1, "2026-12-03", "-1"), "amount");

        assertThat(state(MAIN)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-001"})
    void refuses_a_row_of_another_loan() {
        String before = state(MAIN);

        assertInvalid(record(MAIN, LEAD_USER, 2, ORDER_D1_1, "2026-12-03", "1003000"), "scheduleItemId");
        // ローンのないファシリティに、ほかのローンの行を記録する
        assertInvalid(record(NO_LOAN, LEAD_USER, null, MAIN_1, "2026-12-03", "21000001"), "scheduleItemId");

        assertThat(state(MAIN)).isEqualTo(before);
        assertThat(state(ORDER)).doesNotContain("19443 ");
    }

    // ---------------------------------------------------------------- A7: BR-001 返済日、BR-002 一度だけ

    @Test
    @UseCase(id = "UC-019", scenario = "A7: 選んだ行を記録できない", businessRules = {"BR-001", "BR-006", "BR-008"},
            requirements = {"NFR-001"})
    void refuses_a_row_due_tomorrow_and_records_the_row_due_today() {
        MvcTestResult shown = open(DUE, LEAD_USER);
        // step 2: 返済日が今日の行は示し、明日の行(ほかのドローダウンの1回目)は示さない
        assertThat(items(shown, "$")).containsExactly(DUE_TODAY);
        String before = state(DUE);

        MvcTestResult tomorrow = record(DUE, LEAD_USER, 1, DUE_TOMORROW, "2026-12-03", "500");
        assertProblem(tomorrow, 409, "/problems/business-rule");
        assertThat(tomorrow).bodyJson().extractingPath("$.reason").asString().isEqualTo("NOT_DUE");
        assertThat(tomorrow).bodyJson().extractingPath("$.scheduleItem.dueDate").asString().isEqualTo("2026-12-04");
        assertThat(state(DUE)).isEqualTo(before);

        // A7 step 2: step 2 に戻ると、返済日が今日の行が示されている
        assertThat(items(open(DUE, LEAD_USER), "$")).containsExactly(DUE_TODAY);

        MvcTestResult today = record(DUE, LEAD_USER, 1, DUE_TODAY, "2026-12-03", "1001000");
        assertThat(today).hasStatusOk();
        // A 90万 / B 60万で按分: 元本 A 60万 / B 40万、利息 A 600 / B 400
        assertThat(distributions(today)).containsExactly(
                "19002 UC019 参加行A 600000 600", "19003 UC019 参加行B 400000 400");
        // BR-006: このドローダウンの行はすべて入金済みだが、ほかのドローダウンの行が残り、元本の残高も 50万円ある
        assertThat(today).bodyJson().extractingPath("$.recording.loanStatus").asString().isEqualTo("ACTIVE");
        assertThat(number(today, "$.recording.principalBalance")).isEqualByComparingTo("500000");
        assertThat(loanRow(DUE)).isEqualTo("ACTIVE 2");
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A7: 選んだ行を記録できない", businessRules = {"BR-002"},
            requirements = {"NFR-002"})
    void refuses_a_row_already_paid() {
        String before = state(ORDER);

        MvcTestResult result = record(ORDER, LEAD_USER, 1, ORDER_D2_PAID, "2026-12-03", "2000");

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("ALREADY_PAID");
        assertThat(state(ORDER)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from loan.repayment where schedule_item_id = ?", Integer.class,
                ORDER_D2_PAID)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- BR-008、A6: 古い行から順に

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-008"})
    void shows_the_oldest_unpaid_row_of_each_drawdown_by_due_date() {
        MvcTestResult result = open(ORDER, LEAD_USER);

        // 19402 の1回目(2026-09-03)と、19403 の2回目(2026-09-04。1回目は記録済み)。19402 の2回目と3回目は示さない
        assertThat(items(result, "$")).containsExactly(ORDER_D1_1, ORDER_D2_2);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A6: 選んだ行より前に入金のない行がある", businessRules = {"BR-008"},
            requirements = {"NFR-002"})
    void refuses_a_later_row_while_an_older_row_of_its_drawdown_is_unpaid() {
        String before = state(ORDER);

        MvcTestResult result = record(ORDER, LEAD_USER, 1, ORDER_D1_2, "2026-12-03", "1002000");

        assertProblem(result, 409, "/problems/business-rule");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.reason").asString().isEqualTo("OLDER_ITEM_UNPAID");
        json.extractingPath("$.scheduleItem.scheduleItemId").asNumber().isEqualTo(19444);
        json.extractingPath("$.olderUnpaidItem.scheduleItemId").asNumber().isEqualTo(19443);
        json.extractingPath("$.olderUnpaidItem.installmentNo").asNumber().isEqualTo(1);
        json.extractingPath("$.olderUnpaidItem.dueDate").asString().isEqualTo("2026-09-03");
        assertThat(state(ORDER)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004", "BR-006", "BR-008"}, requirements = {"NFR-001"})
    void records_the_rows_of_a_drawdown_oldest_first() {
        MvcTestResult first = record(ORDER, LEAD_USER, 1, ORDER_D1_1, "2026-12-03", "1003000");

        assertThat(first).hasStatusOk();
        // A 300万 / B 200万で按分
        assertThat(distributions(first)).containsExactly(
                "19002 UC019 参加行A 600000 1800", "19003 UC019 参加行B 400000 1200");
        // step 2 に戻ると、同じドローダウンの次の行が示される
        assertThat(items(first, "$.recording")).containsExactly(ORDER_D2_2, ORDER_D1_2);
        // BR-006: 返済日を過ぎて入金のない行が残っても、このユースケースは遅延中にしない
        assertThat(first).bodyJson().extractingPath("$.recording.loanStatus").asString().isEqualTo("ACTIVE");

        MvcTestResult second = record(ORDER, LEAD_USER, 2, ORDER_D1_2, "2026-12-03", "1002000");

        assertThat(second).hasStatusOk();
        // A 240万 / B 160万で按分
        assertThat(distributions(second)).containsExactly(
                "19002 UC019 参加行A 600000 1200", "19003 UC019 参加行B 400000 800");
        assertThat(items(second, "$.recording")).containsExactly(ORDER_D2_2, ORDER_D1_3);
        assertThat(loanShares(ORDER)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 1_800_000L, B, 1_200_000L));
        assertThat(loanRow(ORDER)).isEqualTo("ACTIVE 3");
    }

    // ---------------------------------------------------------------- BR-006: ローンの状態

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-004", "BR-005", "BR-006"}, requirements = {"NFR-001"})
    void the_last_unpaid_row_pays_off_the_loan() {
        MvcTestResult result = record(COMPLETE, LEAD_USER, 3, COMPLETE_LAST, "2026-12-03", "500101");

        assertThat(result).hasStatusOk();
        // 元本は持分そのもの。利息 100円は A 60.00008 / B 39.99992 で、端数の1円は小数部の大きい B へ
        assertThat(distributions(result)).containsExactly(
                "19002 UC019 参加行A 300001 60", "19003 UC019 参加行B 200000 40");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.recording.loanStatus").asString().isEqualTo("COMPLETED");
        assertThat(number(result, "$.recording.principalBalance")).isEqualByComparingTo("0");
        assertThat(loanShare(result, "$.recording", A)).isEqualByComparingTo("0");
        assertThat(loanShare(result, "$.recording", B)).isEqualByComparingTo("0");
        // A1: もう記録する行はない
        assertThat(items(result, "$.recording")).isEmpty();
        assertThat(loanRow(COMPLETE)).isEqualTo("COMPLETED 4");
        assertThat(loanShares(COMPLETE)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 0L, B, 0L));
    }

    @Test
    @UseCase(id = "UC-019", businessRules = {"BR-006"})
    void an_overdue_loan_is_being_repaid_again_once_no_row_is_past_due_and_unpaid() {
        // 2回目を記録しても、返済日(2026-11-04)を過ぎた3回目が残る
        MvcTestResult second = record(OVERDUE, LEAD_USER, 2, OVERDUE_2, "2026-12-03", "1002000");
        assertThat(second).hasStatusOk();
        assertThat(second).bodyJson().extractingPath("$.recording.loanStatus").asString().isEqualTo("OVERDUE");

        // 3回目を記録すると、残る4回目の返済日は今日で、まだ過ぎていない
        MvcTestResult third = record(OVERDUE, LEAD_USER, 3, OVERDUE_3, "2026-12-03", "1001500");
        assertThat(third).hasStatusOk();
        assertThat(third).bodyJson().extractingPath("$.recording.loanStatus").asString().isEqualTo("ACTIVE");
        assertThat(number(third, "$.recording.principalBalance")).isEqualByComparingTo("1000000");
        assertThat(loanRow(OVERDUE)).isEqualTo("ACTIVE 4");
    }

    // ---------------------------------------------------------------- A4、NFR-003: 別の操作

    @Test
    @UseCase(id = "UC-019", scenario = "A4: 記録の間に同じ行が記録された", requirements = {"NFR-003"})
    void refuses_when_the_loan_changed_after_it_was_shown() {
        String before = state(MAIN);

        assertProblem(record(MAIN, LEAD_USER, 1, MAIN_1, "2026-12-03", "21000001"), 409,
                "/problems/concurrent-change");
        assertProblem(record(MAIN, LEAD_USER, null, MAIN_1, "2026-12-03", "21000001"), 409,
                "/problems/concurrent-change");
        // ローンがなかったのに、あったとして記録した
        assertProblem(record(NO_LOAN, LEAD_USER, 0, MAIN_1, "2026-12-03", "21000001"), 409,
                "/problems/concurrent-change");

        assertThat(state(MAIN)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "A4: 記録の間に同じ行が記録された", requirements = {"NFR-003"})
    void a_repayment_recorded_by_another_user_after_the_rows_were_shown_makes_the_lead_look_again() {
        MvcTestResult shown = open(ORDER, LEAD_USER);
        assertThat(shown).bodyJson().extractingPath("$.loanVersion").asNumber().isEqualTo(1);
        // 別の操作: もう一人の担当者が、同じ行を先に記録する
        assertThat(record(ORDER, LEAD_USER2, 1, ORDER_D1_1, "2026-12-03", "1003000")).hasStatusOk();
        String before = state(ORDER);

        assertProblem(record(ORDER, LEAD_USER, 1, ORDER_D1_1, "2026-12-03", "1003000"), 409,
                "/problems/concurrent-change");
        assertProblem(record(ORDER, LEAD_USER, 1, ORDER_D2_2, "2026-12-03", "2002000"), 409,
                "/problems/concurrent-change");
        assertThat(state(ORDER)).isEqualTo(before);

        // A4 step 2: step 2 に戻ると、記録された行は示されず、ほかの行を記録できる
        MvcTestResult again = open(ORDER, LEAD_USER);
        assertThat(items(again, "$")).containsExactly(ORDER_D2_2, ORDER_D1_2);
        int version = JsonPath.read(content(again), "$.loanVersion");
        assertThat(record(ORDER, LEAD_USER, version, ORDER_D2_2, "2026-12-03", "2002000")).hasStatusOk();
    }

    /**
     * 確かめた後、記録するまでの間に、別の操作がローンのシェアパイを変えた場合(A4)。入金の書き込みのトリガーで、
     * ローンの版を進める。テストのトランザクションの外で動かす。
     */
    @Test
    @UseCase(id = "UC-019", scenario = "A4: 記録の間に同じ行が記録された", requirements = {"NFR-002", "NFR-003"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void records_nothing_when_another_operation_changes_the_loan_meanwhile() {
        String before = state(RACE);
        jdbc.execute("""
                create or replace function loan.uc019_race() returns trigger language plpgsql as $$
                begin
                  if new.schedule_item_id = 19460 then
                    update loan.loan set version = version + 1 where id = 19357;
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc019_race before insert on loan.repayment"
                + " for each row execute function loan.uc019_race()");
        try {
            MvcTestResult result = record(RACE, LEAD_USER, 1, RACE_ITEM, "2026-12-03", "1001000");

            // A4 step 1: 入金も配分も記録せず、別の操作で変わったことを示す
            assertProblem(result, 409, "/problems/concurrent-change");
            assertThat(state(RACE)).isEqualTo(before);
        } finally {
            jdbc.execute("drop trigger if exists uc019_race on loan.repayment");
            jdbc.execute("drop function if exists loan.uc019_race()");
        }
    }

    /**
     * 確かめた後、記録するまでの間に、別の操作が同じ行の入金を記録した場合(A4、BR-002)。入金の書き込みのトリガーで、
     * 同じ行の入金を先に書き込む。テストのトランザクションの外で動かす。
     */
    @Test
    @UseCase(id = "UC-019", scenario = "A4: 記録の間に同じ行が記録された", businessRules = {"BR-002"},
            requirements = {"NFR-002", "NFR-003"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void records_nothing_when_another_operation_records_the_same_row_meanwhile() {
        String before = state(RACE_SAME);
        jdbc.execute("""
                create or replace function loan.uc019_race_same() returns trigger language plpgsql as $$
                begin
                  if new.schedule_item_id = 19461 and pg_trigger_depth() = 1 then
                    insert into loan.repayment (loan_id, schedule_item_id, received_on, principal, interest,
                                                recorded_by, recorded_at)
                    values (19358, 19461, date '2026-12-03', 1000000, 1000, 19102, timestamp '2026-12-03 09:59:00');
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc019_race_same before insert on loan.repayment"
                + " for each row execute function loan.uc019_race_same()");
        try {
            MvcTestResult result = record(RACE_SAME, LEAD_USER, 1, RACE_SAME_ITEM, "2026-12-03", "1001000");

            assertProblem(result, 409, "/problems/concurrent-change");
            assertThat(state(RACE_SAME)).isEqualTo(before);
        } finally {
            jdbc.execute("drop trigger if exists uc019_race_same on loan.repayment");
            jdbc.execute("drop function if exists loan.uc019_race_same()");
        }
    }

    // ---------------------------------------------------------------- A5: 記録をやめる

    @Test
    @UseCase(id = "UC-019", scenario = "A5: 担当者が記録をやめる")
    void showing_the_rows_records_nothing() {
        String before = state(MAIN);

        assertThat(open(MAIN, LEAD_USER)).hasStatusOk();
        assertThat(open(MAIN, LEAD_USER)).hasStatusOk();

        assertThat(state(MAIN)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- 前提条件、NFR-007

    @Test
    @UseCase(id = "UC-019", scenario = "Preconditions", requirements = {"NFR-007"})
    void only_the_lead_bank_of_the_facility_sees_the_loan() {
        String before = state(MAIN);
        for (long user : List.of(OTHER_BANK_USER, A_USER, BORROWER_USER)) {
            assertProblem(open(MAIN, user), 404, "/problems/not-found");
            assertProblem(record(MAIN, user, 2, MAIN_1, "2026-12-03", "21000001"), 404, "/problems/not-found");
        }
        assertThat(state(MAIN)).isEqualTo(before);
    }

    @Test
    @UseCase(id = "UC-019", scenario = "Preconditions", requirements = {"NFR-007"})
    void a_facility_that_does_not_exist_is_not_found() {
        assertProblem(open(NO_SUCH_FACILITY, LEAD_USER), 404, "/problems/not-found");
        assertProblem(record(NO_SUCH_FACILITY, LEAD_USER, 0, MAIN_1, "2026-12-03", "21000001"), 404,
                "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-019", scenario = "Preconditions")
    void a_user_who_is_not_a_business_user_cannot_record() {
        String before = state(MAIN);

        assertProblem(open(MAIN, LEAD_ADMIN), 403, "/problems/forbidden");
        assertProblem(record(MAIN, LEAD_ADMIN, 2, MAIN_1, "2026-12-03", "21000001"), 403, "/problems/forbidden");

        assertThat(state(MAIN)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- NFR-002: 原子性

    /**
     * 入金と配分を記録した後、ローンのシェアパイの書き込みで失敗させ、何も残らないことを確かめる。
     * テストのトランザクションの外で動かす(本番と同じく、サービスのトランザクションがロールバックする)。
     */
    @Test
    @UseCase(id = "UC-019", requirements = {"NFR-002"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leaves_no_repayment_distribution_or_loan_change_when_writing_the_loan_share_pie_fails() {
        String before = state(ATOMIC);
        jdbc.execute("""
                create or replace function loan.uc019_fail_share() returns trigger language plpgsql as $$
                begin
                  if new.loan_id = 19359 then
                    raise exception 'injected failure for UC-019 NFR-002';
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc019_fail_share before update on loan.loan_share"
                + " for each row execute function loan.uc019_fail_share()");
        try {
            MvcTestResult result = record(ATOMIC, LEAD_USER, 1, ATOMIC_ITEM, "2026-12-03", "1001000");

            // 例外はアプリの例外ハンドラで扱わず、サーブレットのコンテナまで届く(500)
            assertThat(result.getUnresolvedException()).isNotNull();
            assertThat(state(ATOMIC)).isEqualTo(before);
        } finally {
            jdbc.execute("drop trigger if exists uc019_fail_share on loan.loan_share");
            jdbc.execute("drop function if exists loan.uc019_fail_share()");
        }
    }

    // ---------------------------------------------------------------- helpers

    private MvcTestResult open(long facilityId, long userId) {
        return mvc.get().uri("/api/facilities/{id}/repayment", facilityId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult record(long facilityId, long userId, Integer loanVersion, long scheduleItemId,
            String receivedOn, String amount) {
        return mvc.post().uri("/api/facilities/{id}/repayment", facilityId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loanVersion": %s, "scheduleItemId": %d, "receivedOn": "%s", "amount": %s}
                        """.formatted(loanVersion, scheduleItemId, receivedOn, amount))
                .exchange();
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

    /** 示された、入金を記録する行の id。 */
    private static List<Long> items(MvcTestResult result, String view) {
        List<Number> ids = JsonPath.read(content(result), view + ".items[*].scheduleItemId");
        return ids.stream().map(Number::longValue).toList();
    }

    private static BigDecimal loanShare(MvcTestResult result, String view, long organizationId) {
        List<Object> values = JsonPath.read(content(result),
                "%s.loanShares[?(@.organizationId == %d)].amount".formatted(view, organizationId));
        assertThat(values).hasSize(1);
        return new BigDecimal(values.getFirst().toString());
    }

    /** step 9: 各参加金融機関への配分を「参加金融機関 会社名 元本 利息」で、参加金融機関の id の順に。 */
    private static List<String> distributions(MvcTestResult result) {
        List<Map<String, Object>> rows = JsonPath.read(content(result), "$.repayment.distributions");
        return rows.stream()
                .map(row -> row.get("organizationId") + " " + row.get("organizationName") + " "
                        + new BigDecimal(row.get("principal").toString()).toPlainString() + " "
                        + new BigDecimal(row.get("interest").toString()).toPlainString())
                .sorted()
                .toList();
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

    /** ファシリティのローンの「状態 版」。 */
    private String loanRow(long facilityId) {
        return jdbc.queryForObject("select status || ' ' || version from loan.loan where facility_id = ?",
                String.class, facilityId);
    }

    private Map<Long, Long> loanShares(long facilityId) {
        Map<Long, Long> shares = new java.util.LinkedHashMap<>();
        jdbc.query("""
                select s.organization_id, s.amount from loan.loan_share s join loan.loan l on l.id = s.loan_id
                where l.facility_id = ?
                """, rs -> {
            shares.put(rs.getLong(1), rs.getLong(2));
        }, facilityId);
        return shares;
    }

    /** ファシリティのローンに記録された入金を「行 入金日 元本 利息 記録した担当者 記録した日時」で、行の順に。 */
    private List<String> repayments(long facilityId) {
        return jdbc.queryForList("""
                select r.schedule_item_id || ' ' || r.received_on || ' ' || r.principal || ' ' || r.interest || ' '
                       || r.recorded_by || ' ' || to_char(r.recorded_at, 'YYYY-MM-DD HH24:MI:SS')
                from loan.repayment r join loan.loan l on l.id = r.loan_id
                where l.facility_id = ? order by r.schedule_item_id
                """, String.class, facilityId);
    }

    /** 行の入金の配分を「参加金融機関 元本 利息」で、参加金融機関の id の順に。 */
    private List<String> persistedDistributions(long scheduleItemId) {
        return jdbc.queryForList("""
                select d.organization_id || ' ' || d.principal || ' ' || d.interest
                from loan.repayment_distribution d join loan.repayment r on r.id = d.repayment_id
                where r.schedule_item_id = ? order by d.organization_id
                """, String.class, scheduleItemId);
    }

    /** Failure Postconditions を比べるための、ローン・ローンのシェアパイ・入金・配分の記録。 */
    private String state(long facilityId) {
        return String.join("\n",
                String.join(";", jdbc.queryForList("select id || ' ' || status || ' ' || version from loan.loan"
                        + " where facility_id = ?", String.class, facilityId)),
                loanShares(facilityId).toString(),
                String.join(";", repayments(facilityId)),
                String.join(";", jdbc.queryForList("""
                        select d.repayment_id || ' ' || d.organization_id || ' ' || d.principal || ' ' || d.interest
                        from loan.repayment_distribution d join loan.repayment r on r.id = d.repayment_id
                        join loan.loan l on l.id = r.loan_id where l.facility_id = ?
                        order by d.repayment_id, d.organization_id
                        """, String.class, facilityId)));
    }
}
