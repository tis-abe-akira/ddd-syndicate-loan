package com.example.syndicateloan.loan.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.loan.client.rateindex.RateIndexClientFake;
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
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
 * UC-016 ドローダウンを依頼する: API の層のテスト(この use case の結合層)。
 *
 * <ul>
 *   <li>コントローラ → サービス → jOOQ → Testcontainers の PostgreSQL。金利指標サービスだけは、
 *       ポートの偽物({@link RateIndexClientFake})に置き換え、外部にもモックのエンドポイントにも届かない。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc016_request_drawdown.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。</li>
 *   <li>業務の「今日」は 2026-12-01(火、日本時間)に固定する。祝日は 2027-01-11(月)だけを登録してある。</li>
 *   <li>拒否の文言は仕様が定めていないので、文言そのものは検証しない。Problem Details の type と、直すべき項目
 *       (field)を検証する。仕様が「示す」と定める値(A3 の利用可能額、A4 の満たさない条件)は、その値や条件の名前が
 *       含まれることだけを見る。</li>
 *   <li>A7(担当者が確定せずにやめる)は画面が入力を捨てるだけで、API には何も届かない。画面のテストで扱う。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC016RequestDrawdownApiTest.Config.class)
class UC016RequestDrawdownApiTest {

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

        @Bean
        @Primary
        RateIndexClientFake rateIndexClientFake() {
            return new RateIndexClientFake();
        }
    }

    // テストデータ(R__uc016_request_drawdown.sql)
    private static final long LEAD = 4001;
    private static final long A = 4002; // 登録 2026-01-06
    private static final long B = 4003; // 登録 2026-01-04(いちばん古い)
    private static final long C = 4004; // 登録 2026-01-07
    private static final long OTHER_BANK = 4005;
    private static final long D = 4007; // 登録 2026-01-08 09:00(E と同じ)
    private static final long E = 4008; // 登録 2026-01-08 09:00(D と同じ)
    private static final long LEAD_USER = 4101;
    private static final long LEAD_ADMIN = 4102; // 業務ユーザーではない
    private static final long OTHER_BANK_USER = 4103;
    private static final long F_FIRST = 4301; // ローンなし。A 5千万 / B 3千万 / リード 2千万
    private static final long F_EVEN = 4302; // ローンなし。A・B・C 1千万ずつ
    private static final long F_LOANED = 4303; // A 5千万 / B 3千万 / C 2千万、ローン A 4,900万 / B 1,500万 / C 1,600万
    private static final long F_REQUESTED = 4304; // 依頼中のドローダウン 4401
    private static final long F_DRAFT = 4305; // 組成中
    private static final long F_PERIOD = 4306; // 引き出せる期間 2026-12-07〜2026-12-25
    private static final long F_OTHER = 4307; // リード銀行は他行
    private static final long F_SAME_TIME = 4308; // ローンなし。D・E 1千万ずつ、登録の日時も同じ
    private static final long REQUESTED_DRAWDOWN = 4401;
    private static final String TODAY = "2026-12-01";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RateIndexClientFake rateIndex;

    @BeforeEach
    void resetRateIndex() {
        rateIndex.reset();
    }

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-002"})
    void shows_the_available_amount_and_each_participants_room_when_the_request_starts() {
        MvcTestResult result = start(F_LOANED, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.facilityId").asNumber().isEqualTo(4303);
        json.extractingPath("$.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.startDate").asString().isEqualTo("2026-11-02");
        json.extractingPath("$.endDate").asString().isEqualTo("2027-03-31");
        json.extractingPath("$.blockedReason").isNull();
        json.extractingPath("$.requestedDrawdown").isNull();
        assertThat(number(result, "$.commitmentAmount")).isEqualByComparingTo("100000000");
        // BR-001: コミットメント額 1億 − ローンの元本の残高 8千万(実行済み・取消しのドローダウンは数えない)
        assertThat(number(result, "$.availableAmount")).isEqualByComparingTo("20000000");
        json.extractingPath("$.participants[*].organizationId").asArray().containsExactlyInAnyOrder(4002, 4003, 4004);
        assertThat(participant(result, A, "organizationName")).isEqualTo("UC016 参加行A");
        // BR-002: 拠出の余地 = ファシリティの持分 − ローンの持分
        assertThat(participantAmount(result, A, "facilityShare")).isEqualByComparingTo("50000000");
        assertThat(participantAmount(result, A, "loanShare")).isEqualByComparingTo("49000000");
        assertThat(participantAmount(result, A, "contributionRoom")).isEqualByComparingTo("1000000");
        assertThat(participantAmount(result, B, "contributionRoom")).isEqualByComparingTo("15000000");
        assertThat(participantAmount(result, C, "contributionRoom")).isEqualByComparingTo("4000000");
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-002"})
    void shows_the_commitment_as_available_and_the_shares_as_rooms_when_there_is_no_loan_yet() {
        MvcTestResult result = start(F_FIRST, LEAD_USER);

        assertThat(result).hasStatusOk();
        assertThat(number(result, "$.availableAmount")).isEqualByComparingTo("100000000");
        assertThat(participantAmount(result, A, "loanShare")).isEqualByComparingTo("0");
        assertThat(participantAmount(result, A, "contributionRoom")).isEqualByComparingTo("50000000");
        assertThat(participantAmount(result, B, "contributionRoom")).isEqualByComparingTo("30000000");
        assertThat(participantAmount(result, LEAD, "contributionRoom")).isEqualByComparingTo("20000000");
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-005", "BR-006", "BR-008"}, requirements = {"NFR-001"})
    void records_the_requested_drawdown_with_contributions_apportioned_by_the_facility_share_pie() {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("10000000", "2026-12-14"));

        assertThat(result).hasStatus(201);
        var json = assertThat(result).bodyJson();
        long id = id(result);
        json.extractingPath("$.facilityId").asNumber().isEqualTo(4301);
        json.extractingPath("$.status").asString().isEqualTo("REQUESTED");
        json.extractingPath("$.purpose").asString().isEqualTo("運転資金");
        json.extractingPath("$.drawdownDate").asString().isEqualTo("2026-12-14");
        json.extractingPath("$.termMonths").asNumber().isEqualTo(60);
        json.extractingPath("$.repaymentMethod").asString().isEqualTo("EQUAL_INSTALLMENT");
        // BR-008: 返済サイクルは毎月
        json.extractingPath("$.repaymentCycle").asString().isEqualTo("MONTHLY");
        assertThat(number(result, "$.amount")).isEqualByComparingTo("10000000");
        assertThat(number(result, "$.annualInterestRate")).isEqualByComparingTo("1.25");
        // step 11: 各参加金融機関への拠出の依頼額
        assertThat(contribution(result, A, "organizationName")).isEqualTo("UC016 参加行A");
        assertThat(contributionAmount(result, A)).isEqualByComparingTo("5000000");
        assertThat(contributionAmount(result, B)).isEqualByComparingTo("3000000");
        assertThat(contributionAmount(result, LEAD)).isEqualByComparingTo("2000000");

        // Success postconditions: 依頼中として、条件と拠出の依頼額が記録される
        assertThat(drawdownRow(id)).containsExactly("4301", "REQUESTED", "10000000", "運転資金", "2026-12-14",
                "1.250000", "60", "MONTHLY", "EQUAL_INSTALLMENT");
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 5_000_000L, B, 3_000_000L, LEAD, 2_000_000L));
        assertAddsUpTo(id, 10_000_000L);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-010"})
    void delivers_the_contribution_request_to_each_participating_institution() {
        long id = id(requested(F_FIRST, fields("10000000", "2026-12-14")));

        // step 10: 参加金融機関 A・B に、拠出の依頼のお知らせが届く。関わらない他行には届かない
        List<Long> organizations = noticedOrganizations(id);
        assertThat(organizations).contains(A, B);
        assertThat(organizations).doesNotContain(OTHER_BANK, C);
        // BR-010: 依頼した側のリード銀行には届けない(リード銀行も 2,000,000 円の拠出を頼まれている)
        assertThat(organizations).doesNotContain(LEAD);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-005", "BR-010"}, requirements = {"NFR-001"})
    void does_not_notify_a_participant_asked_for_zero_yen_but_records_its_request() {
        // 1円を A 5 : B 3 : リード銀行 2 で按分すると、小数部の大きい A が1円、B とリード銀行は0円(BR-005)
        long id = id(requested(F_FIRST, fields("1", "2026-12-14")));

        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 1L, B, 0L, LEAD, 0L));
        // BR-010: 0円の B には届けない。届くのは A だけ
        assertThat(noticedOrganizations(id)).isNotEmpty().containsOnly(A);
    }

    // ---------------------------------------------------------------- BR-003: 引き出す額

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-003", "BR-005"}, requirements = {"NFR-001"})
    void accepts_an_amount_of_one_yen() {
        long id = id(requested(F_FIRST, fields("1", "2026-12-14")));

        // BR-005: 正確な値は A 0.5 / B 0.3 / リード 0.2。端数の1円は小数部の大きい A へ
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 1L, B, 0L, LEAD, 0L));
        assertAddsUpTo(id, 1L);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外", businessRules = {"BR-003"})
    void rejects_an_amount_below_one_yen() {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("0", "2026-12-14"));

        assertInvalid(result, "amount");
        assertNothingRecorded(F_FIRST);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-003", "BR-005"}, requirements = {"NFR-001"})
    void accepts_an_amount_equal_to_the_available_amount() {
        long id = id(requested(F_FIRST, fields("100000000", "2026-12-14")));

        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 50_000_000L, B, 30_000_000L, LEAD, 20_000_000L));
        assertAddsUpTo(id, 100_000_000L);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A3: 引き出す額が利用可能額を超える", businessRules = {"BR-001", "BR-003"})
    void rejects_an_amount_above_the_available_amount_and_shows_the_available_amount() {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("100000001", "2026-12-14"));

        assertInvalid(result, "amount");
        assertThat(messageOf(result, "amount")).contains("100,000,000");
        assertNothingRecorded(F_FIRST);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A3: 引き出す額が利用可能額を超える", businessRules = {"BR-001", "BR-003"})
    void limits_the_amount_to_the_commitment_minus_the_loans_principal_balance() {
        MvcTestResult result = request(F_LOANED, LEAD_USER, fields("20000001", "2026-12-14"));

        assertInvalid(result, "amount");
        assertThat(messageOf(result, "amount")).contains("20,000,000");
        assertNothingRecorded(F_LOANED);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外", requirements = {"C-013"})
    void rejects_an_amount_that_is_not_a_whole_yen() {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("1000.5", "2026-12-14"));

        assertInvalid(result, "amount");
        assertNothingRecorded(F_FIRST);
    }

    // ---------------------------------------------------------------- BR-004: 実行日

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-004"}, requirements = {"C-005"})
    void accepts_today_as_the_drawdown_date() {
        long id = id(requested(F_FIRST, fields("10000000", TODAY)));

        assertThat(drawdownRow(id).get(4)).isEqualTo(TODAY);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A4: 実行日が正しくない", businessRules = {"BR-004"})
    void rejects_a_drawdown_date_before_today() {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("10000000", "2026-11-30"));

        assertInvalid(result, "drawdownDate");
        assertThat(messageOf(result, "drawdownDate")).contains("今日");
        assertNothingRecorded(F_FIRST);
    }

    /** 土日、12月31日〜1月3日、登録した祝日は、銀行営業日でない。 */
    @ParameterizedTest
    @ValueSource(strings = {"2026-12-05", "2026-12-06", "2026-12-31", "2027-01-01", "2027-01-11"})
    @UseCase(id = "UC-016", scenario = "A4: 実行日が正しくない", businessRules = {"BR-004"}, requirements = {"C-005"})
    void rejects_a_drawdown_date_that_is_not_a_bank_business_day(String date) {
        MvcTestResult result = request(F_FIRST, LEAD_USER, fields("10000000", date));

        assertInvalid(result, "drawdownDate");
        assertThat(messageOf(result, "drawdownDate")).contains("銀行営業日");
        assertNothingRecorded(F_FIRST);
    }

    /** 休業日の隣の銀行営業日(金曜、12月30日、1月4日、祝日の翌日)。 */
    @ParameterizedTest
    @ValueSource(strings = {"2026-12-04", "2026-12-30", "2027-01-04", "2027-01-12"})
    @UseCase(id = "UC-016", businessRules = {"BR-004"}, requirements = {"C-005"})
    void accepts_a_bank_business_day_next_to_a_closed_day(String date) {
        long id = id(requested(F_FIRST, fields("10000000", date)));

        assertThat(drawdownRow(id).get(4)).isEqualTo(date);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-07", "2026-12-25"})
    @UseCase(id = "UC-016", businessRules = {"BR-004"})
    void accepts_the_first_and_the_last_day_of_the_drawdown_period(String date) {
        long id = id(requested(F_PERIOD, fields("2000000", date)));

        assertThat(drawdownRow(id).get(4)).isEqualTo(date);
    }

    /** 期間の前日・翌日は週末なので、期間の外の銀行営業日(直前の金曜、直後の月曜)で確かめる。 */
    @ParameterizedTest
    @ValueSource(strings = {"2026-12-04", "2026-12-28"})
    @UseCase(id = "UC-016", scenario = "A4: 実行日が正しくない", businessRules = {"BR-004"})
    void rejects_a_drawdown_date_outside_the_drawdown_period(String date) {
        MvcTestResult result = request(F_PERIOD, LEAD_USER, fields("2000000", date));

        assertInvalid(result, "drawdownDate");
        assertThat(messageOf(result, "drawdownDate")).contains("期間");
        assertNothingRecorded(F_PERIOD);
    }

    // ---------------------------------------------------------------- BR-008: 返済の条件 / A5

    @ParameterizedTest
    @ValueSource(ints = {1, 600})
    @UseCase(id = "UC-016", businessRules = {"BR-008"})
    void accepts_a_repayment_term_of_one_to_six_hundred_months(int termMonths) {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("termMonths", String.valueOf(termMonths));

        long id = id(requested(F_FIRST, fields));

        assertThat(drawdownRow(id).get(6)).isEqualTo(String.valueOf(termMonths));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 601})
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外", businessRules = {"BR-008"})
    void rejects_a_repayment_term_outside_one_to_six_hundred_months(int termMonths) {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("termMonths", String.valueOf(termMonths));

        assertInvalid(request(F_FIRST, LEAD_USER, fields), "termMonths");
        assertNothingRecorded(F_FIRST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "100"})
    @UseCase(id = "UC-016", businessRules = {"BR-008"})
    void accepts_an_annual_interest_rate_of_zero_to_one_hundred_percent(String rate) {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("annualInterestRate", rate);

        long id = id(requested(F_FIRST, fields));

        assertThat(new BigDecimal(drawdownRow(id).get(5))).isEqualByComparingTo(rate);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.000001", "100.000001"})
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外", businessRules = {"BR-008"})
    void rejects_an_annual_interest_rate_outside_zero_to_one_hundred_percent(String rate) {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("annualInterestRate", rate);

        assertInvalid(request(F_FIRST, LEAD_USER, fields), "annualInterestRate");
        assertNothingRecorded(F_FIRST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"EQUAL_INSTALLMENT", "BULLET_PAYMENT"})
    @UseCase(id = "UC-016", businessRules = {"BR-008"})
    void accepts_equal_installments_or_a_bullet_payment(String method) {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("repaymentMethod", quoted(method));

        long id = id(requested(F_FIRST, fields));

        assertThat(drawdownRow(id).get(8)).isEqualTo(method);
        assertThat(drawdownRow(id).get(7)).isEqualTo("MONTHLY");
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外", businessRules = {"BR-008"})
    void rejects_another_repayment_method() {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("repaymentMethod", quoted("BALLOON"));

        assertInvalid(request(F_FIRST, LEAD_USER, fields), "repaymentMethod");
        assertNothingRecorded(F_FIRST);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外")
    void shows_every_required_item_that_is_empty() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("amount", "null");
        fields.put("purpose", quoted(" "));
        fields.put("drawdownDate", "null");
        fields.put("termMonths", "null");
        fields.put("repaymentMethod", "null");
        fields.put("annualInterestRate", "null");

        assertInvalid(request(F_FIRST, LEAD_USER, fields),
                "amount", "purpose", "drawdownDate", "termMonths", "repaymentMethod", "annualInterestRate");
        assertNothingRecorded(F_FIRST);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外")
    void accepts_a_purpose_of_five_hundred_characters() {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("purpose", quoted("あ".repeat(500)));

        long id = id(requested(F_FIRST, fields));

        assertThat(drawdownRow(id).get(3)).hasSize(500);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A5: 入力の値が範囲の外")
    void rejects_a_purpose_longer_than_five_hundred_characters() {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("purpose", quoted("あ".repeat(501)));

        assertInvalid(request(F_FIRST, LEAD_USER, fields), "purpose");
        assertNothingRecorded(F_FIRST);
    }

    // ---------------------------------------------------------------- BR-005: 按分と端数

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_the_yen_left_over_to_the_largest_fractions_first() {
        long id = id(requested(F_FIRST, fields("9", "2026-12-14")));

        // 正確な値は A 4.5 / B 2.7 / リード 1.8。残った2円は小数部の大きいリードと B へ(持分の大きさは見ない)
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 4L, B, 3L, LEAD, 2L));
        assertAddsUpTo(id, 9L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_the_yen_left_over_to_the_larger_share_when_fractions_are_equal() {
        long id = id(requested(F_FIRST, fields("5", "2026-12-14")));

        // 正確な値は A 2.5 / B 1.5 / リード 1.0。A と B の小数部が同じなので、持分の大きい A へ
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(A, 3L, B, 1L, LEAD, 1L));
        assertAddsUpTo(id, 5L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_the_yen_left_over_to_the_oldest_registered_participant_when_fractions_and_shares_are_equal() {
        long id = id(requested(F_EVEN, fields("100", "2026-12-14")));

        // 正確な値はどれも 33.33…。小数部も持分も同じなので、登録の古い B へ(id は A のほうが小さい)
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(B, 34L, A, 33L, C, 33L));
        assertAddsUpTo(id, 100L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_two_yen_left_over_in_registration_order() {
        long id = id(requested(F_EVEN, fields("101", "2026-12-14")));

        // 登録の古い順は B → A → C
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(B, 34L, A, 34L, C, 33L));
        assertAddsUpTo(id, 101L);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-005"}, requirements = {"NFR-001"})
    void gives_the_yen_left_over_by_identifier_when_registered_at_the_same_time() {
        long id = id(requested(F_SAME_TIME, fields("3", "2026-12-14")));

        // 正確な値はどちらも 1.5。小数部も持分も登録の日時も同じなので、識別子の小さい D へ
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(D, 2L, E, 1L));
        assertAddsUpTo(id, 3L);
    }

    // ---------------------------------------------------------------- BR-006 / A6: 拠出の余地

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-002", "BR-006"}, requirements = {"NFR-001"})
    void accepts_an_apportioned_amount_equal_to_the_participants_room() {
        long id = id(requested(F_LOANED, fields("2000000", "2026-12-14")));

        // A の按分 1,000,000 は、A の余地 1,000,000 ちょうど
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 1_000_000L, B, 600_000L, C, 400_000L));
        assertAddsUpTo(id, 2_000_000L);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-002", "BR-006"})
    void shows_the_participant_whose_apportioned_amount_exceeds_its_room_by_one_yen() {
        MvcTestResult result = request(F_LOANED, LEAD_USER, fields("2000002", "2026-12-14"));

        // 正確な値は A 1,000,001 / B 600,000.6 / C 400,000.4。A は余地 1,000,000 を1円超える
        assertProblem(result, 409, "/problems/contribution-room-exceeded");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.excesses[*].organizationId").asArray().containsExactly(4002);
        assertThat(number(result, "$.excesses[0].excessAmount")).isEqualByComparingTo("1");
        assertNothingRecorded(F_LOANED);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-006"})
    void shows_the_participants_beyond_their_room_and_the_excess_and_records_nothing() {
        MvcTestResult result = request(F_LOANED, LEAD_USER, fields("20000000", "2026-12-14"));

        // 按分は A 1千万 / B 6百万 / C 4百万。A だけが余地 1百万を 9百万超える(C は余地ちょうど)
        assertProblem(result, 409, "/problems/contribution-room-exceeded");
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.excesses[*].organizationId").asArray().containsExactly(4002);
        assertThat(number(result, "$.excesses[0].requestedAmount")).isEqualByComparingTo("10000000");
        assertThat(number(result, "$.excesses[0].contributionRoom")).isEqualByComparingTo("1000000");
        assertThat(number(result, "$.excesses[0].excessAmount")).isEqualByComparingTo("9000000");
        // Failure postconditions: 何も記録されず、ファシリティとローンのシェアパイは変わらない
        assertNothingRecorded(F_LOANED);
        assertThat(loanShares(F_LOANED)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 49_000_000L, B, 15_000_000L, C, 16_000_000L));
        assertThat(facilityShares(F_LOANED)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 50_000_000L, B, 30_000_000L, C, 20_000_000L));
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-006"},
            requirements = {"NFR-001"})
    void records_the_amounts_the_lead_specifies_within_each_room() {
        Map<String, String> fields = fields("20000000", "2026-12-14");
        fields.put("contributions", contributionsJson(Map.of(A, "1000000", B, "15000000", C, "4000000")));

        MvcTestResult result = request(F_LOANED, LEAD_USER, fields);

        assertThat(result).hasStatus(201);
        long id = id(result);
        assertThat(contributionAmount(result, A)).isEqualByComparingTo("1000000");
        assertThat(contributions(id)).containsExactlyInAnyOrderEntriesOf(Map.of(
                A, 1_000_000L, B, 15_000_000L, C, 4_000_000L));
        assertAddsUpTo(id, 20_000_000L);
        assertThat(noticedOrganizations(id)).contains(A, B, C);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-006"})
    void rejects_a_specified_amount_above_the_participants_room() {
        Map<String, String> fields = fields("20000000", "2026-12-14");
        fields.put("contributions", contributionsJson(Map.of(A, "1000001", B, "14999999", C, "4000000")));

        assertInvalid(request(F_LOANED, LEAD_USER, fields), "contributions[4002]");
        assertNothingRecorded(F_LOANED);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-006"},
            requirements = {"NFR-001"})
    void rejects_specified_amounts_that_do_not_add_up_to_the_amount_drawn() {
        Map<String, String> fields = fields("20000000", "2026-12-14");
        fields.put("contributions", contributionsJson(Map.of(A, "1000000", B, "14999999", C, "4000000")));

        assertInvalid(request(F_LOANED, LEAD_USER, fields), "contributions");
        assertNothingRecorded(F_LOANED);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A6: 按分した依頼額が拠出の余地を超える", businessRules = {"BR-006"})
    void rejects_specified_amounts_that_leave_out_a_participant() {
        Map<String, String> fields = fields("20000000", "2026-12-14");
        fields.put("contributions", contributionsJson(Map.of(A, "1000000", B, "15000000")));

        assertInvalid(request(F_LOANED, LEAD_USER, fields), "contributions[4004]");
        assertNothingRecorded(F_LOANED);
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-006"})
    void decides_the_amounts_by_the_share_pie_when_no_apportioned_amount_exceeds_a_room() {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("contributions", contributionsJson(Map.of(A, "4000000", B, "4000000", LEAD, "2000000")));

        assertInvalid(request(F_FIRST, LEAD_USER, fields), "contributions");
        assertNothingRecorded(F_FIRST);
    }

    // ---------------------------------------------------------------- BR-007 / A2: 依頼中のドローダウン

    @Test
    @UseCase(id = "UC-016", scenario = "A2: 依頼中のドローダウンがすでにある", businessRules = {"BR-007"})
    void shows_the_requested_drawdown_when_one_exists() {
        MvcTestResult result = start(F_REQUESTED, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_REQUESTED");
        json.extractingPath("$.requestedDrawdown.id").asNumber().isEqualTo(4401);
        json.extractingPath("$.requestedDrawdown.drawdownDate").asString().isEqualTo("2026-12-10");
        assertThat(number(result, "$.requestedDrawdown.amount")).isEqualByComparingTo("10000000");
        json.extractingPath("$.requestedDrawdown.contributions[*].organizationId").asArray()
                .containsExactlyInAnyOrder(4002, 4003);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A2: 依頼中のドローダウンがすでにある", businessRules = {"BR-007"})
    void rejects_a_new_request_while_a_drawdown_is_requested() {
        MvcTestResult result = request(F_REQUESTED, LEAD_USER, fields("10000000", "2026-12-14"));

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(drawdownIds(F_REQUESTED)).containsExactly(REQUESTED_DRAWDOWN);
        assertThat(noticeCount()).isZero();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A2: 依頼中のドローダウンがすでにある", businessRules = {"BR-007"})
    void blocks_a_second_request_after_the_first_is_recorded() {
        long first = id(requested(F_FIRST, fields("10000000", "2026-12-14")));

        MvcTestResult second = request(F_FIRST, LEAD_USER, fields("5000000", "2026-12-15"));

        assertProblem(second, 409, "/problems/business-rule");
        assertThat(drawdownIds(F_FIRST)).containsExactly(first);
        MvcTestResult view = start(F_FIRST, LEAD_USER);
        assertThat(view).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("DRAWDOWN_REQUESTED");
        assertThat(number(view, "$.requestedDrawdown.id").longValueExact()).isEqualTo(first);
    }

    /**
     * 依頼中かを確かめた後、記録するまでの間に、別の操作が同じファシリティの依頼中のドローダウンを記録した場合。
     * トリガーで、その別の操作を差し込む。テストのトランザクションの外で動かす。
     */
    @Test
    @UseCase(id = "UC-016", scenario = "A2: 依頼中のドローダウンがすでにある", businessRules = {"BR-007"},
            requirements = {"NFR-002"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void keeps_one_requested_drawdown_when_another_operation_records_one_first() {
        jdbc.execute("""
                create or replace function loan.uc016_race() returns trigger language plpgsql as $$
                begin
                  if new.purpose <> 'UC016 先に記録された依頼' then
                    insert into loan.drawdown (facility_id, amount, purpose, annual_interest_rate, drawdown_date,
                                               term_months, repayment_cycle, repayment_method, status)
                    values (new.facility_id, 1, 'UC016 先に記録された依頼', 1, new.drawdown_date, 1,
                            'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED');
                  end if;
                  return new;
                end $$
                """);
        jdbc.execute("create trigger uc016_race before insert on loan.drawdown"
                + " for each row execute function loan.uc016_race()");
        try {
            MvcTestResult result = request(F_FIRST, LEAD_USER, fields("10000000", "2026-12-14"));

            assertProblem(result, 409, "/problems/concurrent-change");
            assertThat(drawdownIds(F_FIRST)).isEmpty();
            assertThat(noticeCount()).isZero();
        } finally {
            jdbc.execute("drop trigger if exists uc016_race on loan.drawdown");
            jdbc.execute("drop function if exists loan.uc016_race()");
            cleanUp(F_FIRST);
        }
    }

    // ---------------------------------------------------------------- A1 / BR-009: 基準金利

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario", businessRules = {"BR-009"}, requirements = {"C-011"})
    void shows_the_base_rate_from_the_rate_index_service() {
        MvcTestResult result = baseRate(F_FIRST, LEAD_USER);

        assertThat(result).hasStatusOk();
        assertThat(number(result, "$.rate")).isEqualByComparingTo(RateIndexClientFake.DEFAULT_RATE);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない", businessRules = {"BR-009"},
            requirements = {"NFR-012", "C-011"})
    void tells_that_the_base_rate_is_unavailable_and_still_accepts_the_request() {
        rateIndex.willBeUnavailable();

        MvcTestResult rate = baseRate(F_FIRST, LEAD_USER);

        assertProblem(rate, 503, "/problems/external-system-unavailable");
        // A1 step 2 / BR-009: 担当者が年利を入力して、依頼を続けられる
        long id = id(requested(F_FIRST, fields("10000000", "2026-12-14")));
        assertThat(drawdownRow(id).get(1)).isEqualTo("REQUESTED");
    }

    @Test
    @UseCase(id = "UC-016", businessRules = {"BR-009"})
    void records_the_annual_interest_rate_the_lead_decides_rather_than_the_base_rate() {
        Map<String, String> fields = fields("10000000", "2026-12-14");
        fields.put("annualInterestRate", "2.5");

        long id = id(requested(F_FIRST, fields));

        assertThat(new BigDecimal(drawdownRow(id).get(5))).isEqualByComparingTo("2.5");
    }

    // ---------------------------------------------------------------- Preconditions / NFR-007

    @Test
    @UseCase(id = "UC-016", scenario = "Preconditions")
    void shows_that_a_facility_under_formation_cannot_be_drawn_from() {
        MvcTestResult result = start(F_DRAFT, LEAD_USER);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.blockedReason").asString().isEqualTo("FACILITY_NOT_FIXED");
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Preconditions")
    void rejects_a_request_on_a_facility_under_formation() {
        MvcTestResult result = request(F_DRAFT, LEAD_USER, fields("10000000", "2026-12-14"));

        assertProblem(result, 409, "/problems/business-rule");
        assertNothingRecorded(F_DRAFT);
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Preconditions", requirements = {"NFR-007"})
    void hides_the_facility_from_a_bank_that_is_not_its_lead() {
        assertProblem(start(F_FIRST, OTHER_BANK_USER), 404, "/problems/not-found");
        assertProblem(baseRate(F_FIRST, OTHER_BANK_USER), 404, "/problems/not-found");
        assertProblem(request(F_FIRST, OTHER_BANK_USER, fields("10000000", "2026-12-14")), 404, "/problems/not-found");
        assertProblem(start(F_OTHER, LEAD_USER), 404, "/problems/not-found");
        assertNothingRecorded(F_FIRST);
        assertThat(rateIndex.calls()).isZero();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Preconditions", requirements = {"NFR-007"})
    void answers_not_found_for_an_unknown_facility() {
        assertProblem(start(4999, LEAD_USER), 404, "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Preconditions")
    void lets_only_a_business_user_of_the_lead_bank_request() {
        assertProblem(start(F_FIRST, LEAD_ADMIN), 403, "/problems/forbidden");
        assertProblem(request(F_FIRST, LEAD_ADMIN, fields("10000000", "2026-12-14")), 403, "/problems/forbidden");
        assertNothingRecorded(F_FIRST);
    }

    // ---------------------------------------------------------------- NFR-002: 原子性

    /**
     * ドローダウンと拠出を記録した後、お知らせの書き込みで失敗させ、何も残らないことを確かめる。
     * テストのトランザクションの外で動かす(本番と同じく、サービスのトランザクションがロールバックする)。
     */
    @Test
    @UseCase(id = "UC-016", requirements = {"NFR-002"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leaves_no_drawdown_or_contribution_when_delivering_the_notices_fails() {
        jdbc.execute("""
                create or replace function notification.uc016_fail_notice() returns trigger language plpgsql as $$
                begin raise exception 'injected failure for UC-016 NFR-002'; end $$
                """);
        jdbc.execute("create trigger uc016_fail_notice before insert on notification.notice"
                + " for each row execute function notification.uc016_fail_notice()");
        try {
            MvcTestResult result = request(F_FIRST, LEAD_USER, fields("10000000", "2026-12-14"));

            // 例外はアプリの例外ハンドラで扱わず、サーブレットのコンテナまで届く(500)
            assertThat(result.getUnresolvedException()).isNotNull();
            assertThat(drawdownIds(F_FIRST)).isEmpty();
            assertThat(jdbc.queryForObject("""
                    select count(*) from loan.drawdown_contribution c
                    join loan.drawdown d on d.id = c.drawdown_id where d.facility_id = ?
                    """, Integer.class, F_FIRST)).isZero();
        } finally {
            jdbc.execute("drop trigger if exists uc016_fail_notice on notification.notice");
            jdbc.execute("drop function if exists notification.uc016_fail_notice()");
            cleanUp(F_FIRST);
        }
    }

    // ---------------------------------------------------------------- helpers

    private MvcTestResult start(long facilityId, long userId) {
        return mvc.get().uri("/api/facilities/{id}/drawdown-request", facilityId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult baseRate(long facilityId, long userId) {
        return mvc.get().uri("/api/facilities/{id}/base-rate", facilityId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private MvcTestResult request(long facilityId, long userId, Map<String, String> fields) {
        String body = fields.entrySet().stream()
                .map(e -> "\"%s\": %s".formatted(e.getKey(), e.getValue()))
                .collect(Collectors.joining(", ", "{", "}"));
        return mvc.post().uri("/api/facilities/{id}/drawdowns", facilityId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    /** リード銀行の担当者の依頼が、記録されたこと。 */
    private MvcTestResult requested(long facilityId, Map<String, String> fields) {
        MvcTestResult result = request(facilityId, LEAD_USER, fields);
        assertThat(result).hasStatus(201);
        return result;
    }

    /** 業務ルールを満たす依頼の項目(JSON の値)。額と実行日だけを変える。 */
    private static Map<String, String> fields(String amount, String drawdownDate) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("amount", amount);
        fields.put("purpose", quoted("運転資金"));
        fields.put("drawdownDate", quoted(drawdownDate));
        fields.put("termMonths", "60");
        fields.put("repaymentMethod", quoted("EQUAL_INSTALLMENT"));
        fields.put("annualInterestRate", "1.25");
        return fields;
    }

    private static String contributionsJson(Map<Long, String> amounts) {
        return amounts.entrySet().stream()
                .map(e -> "{\"organizationId\": %d, \"amount\": %s}".formatted(e.getKey(), e.getValue()))
                .collect(Collectors.joining(", ", "[", "]"));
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

    private static long id(MvcTestResult result) {
        return ((Number) JsonPath.read(content(result), "$.id")).longValue();
    }

    private static BigDecimal number(MvcTestResult result, String path) {
        Object value = JsonPath.read(content(result), path);
        if (value instanceof List<?> values) {
            assertThat(values).hasSize(1);
            value = values.getFirst();
        }
        return new BigDecimal(value.toString());
    }

    private static Object participant(MvcTestResult result, long organizationId, String field) {
        List<Object> values = JsonPath.read(content(result),
                "$.participants[?(@.organizationId == %d)].%s".formatted(organizationId, field));
        assertThat(values).hasSize(1);
        return values.getFirst();
    }

    private static BigDecimal participantAmount(MvcTestResult result, long organizationId, String field) {
        return new BigDecimal(participant(result, organizationId, field).toString());
    }

    private static Object contribution(MvcTestResult result, long organizationId, String field) {
        List<Object> values = JsonPath.read(content(result),
                "$.contributions[?(@.organizationId == %d)].%s".formatted(organizationId, field));
        assertThat(values).hasSize(1);
        return values.getFirst();
    }

    private static BigDecimal contributionAmount(MvcTestResult result, long organizationId) {
        return new BigDecimal(contribution(result, organizationId, "requestedAmount").toString());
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

    /** Failure postconditions: 新しいドローダウンも、拠出の依頼も、お知らせも記録されない。 */
    private void assertNothingRecorded(long facilityId) {
        assertThat(jdbc.queryForObject("select count(*) from loan.drawdown where facility_id = ? and id not between 4000 and 4999",
                Integer.class, facilityId)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from loan.drawdown_contribution c join loan.drawdown d on d.id = c.drawdown_id
                where d.facility_id = ? and d.id not between 4000 and 4999
                """, Integer.class, facilityId)).isZero();
        assertThat(noticeCount()).isZero();
    }

    /** NFR-001: 拠出の依頼額の合計は、引き出す額に1円の差もなく等しい。 */
    private void assertAddsUpTo(long drawdownId, long amount) {
        assertThat(jdbc.queryForObject("select sum(requested_amount) from loan.drawdown_contribution where drawdown_id = ?",
                Long.class, drawdownId)).isEqualTo(amount);
        assertThat(jdbc.queryForObject("select amount from loan.drawdown where id = ?", Long.class, drawdownId))
                .isEqualTo(amount);
    }

    /** ファシリティ、状態、額、使途、実行日、年利、返済期間、返済サイクル、返済方法。 */
    private List<String> drawdownRow(long drawdownId) {
        return jdbc.queryForObject("""
                select facility_id, status, amount, purpose, drawdown_date, annual_interest_rate, term_months,
                       repayment_cycle, repayment_method
                from loan.drawdown where id = ?
                """, (rs, n) -> List.of(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getDate(5).toLocalDate().toString(), rs.getBigDecimal(6).toPlainString(), rs.getString(7),
                rs.getString(8), rs.getString(9)), drawdownId);
    }

    private List<Long> drawdownIds(long facilityId) {
        return jdbc.queryForList("select id from loan.drawdown where facility_id = ? and status = 'REQUESTED' order by id",
                Long.class, facilityId);
    }

    private Map<Long, Long> contributions(long drawdownId) {
        Map<Long, Long> contributions = new LinkedHashMap<>();
        jdbc.query("select organization_id, requested_amount from loan.drawdown_contribution where drawdown_id = ?",
                rs -> {
                    contributions.put(rs.getLong(1), rs.getLong(2));
                }, drawdownId);
        return contributions;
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

    private Map<Long, Long> facilityShares(long facilityId) {
        Map<Long, Long> shares = new LinkedHashMap<>();
        jdbc.query("select organization_id, amount from facility.facility_share where facility_id = ?", rs -> {
            shares.put(rs.getLong(1), rs.getLong(2));
        }, facilityId);
        return shares;
    }

    /** ドローダウンについてのお知らせを受け取った利用者の、利用組織。 */
    private List<Long> noticedOrganizations(long drawdownId) {
        return jdbc.queryForList("""
                select u.organization_id from notification.notice n join organization.app_user u on u.id = n.recipient_id
                where n.subject_ref = ?
                """, Long.class, "drawdown:" + drawdownId);
    }

    private int noticeCount() {
        return jdbc.queryForObject("select count(*) from notification.notice where subject_ref like 'drawdown:%'",
                Integer.class);
    }

    /** トランザクションの外で動かしたテストの後始末。 */
    private void cleanUp(long facilityId) {
        jdbc.update("""
                delete from notification.notice where subject_ref in
                  (select 'drawdown:' || id from loan.drawdown where facility_id = ? and id not between 4000 and 4999)
                """, facilityId);
        jdbc.update("""
                delete from loan.drawdown_contribution where drawdown_id in
                  (select id from loan.drawdown where facility_id = ? and id not between 4000 and 4999)
                """, facilityId);
        jdbc.update("delete from loan.drawdown where facility_id = ? and id not between 4000 and 4999", facilityId);
    }
}
