package com.example.syndicateloan.facility.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.usecase.UseCase;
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
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-015 ファシリティを組成する: API の層のテスト(この use case の結合層)。
 *
 * <ul>
 *   <li>コントローラ → サービス → jOOQ → Testcontainers の PostgreSQL。何もモックしない。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc015_form_facility.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。</li>
 *   <li>業務の「今日」は 2026-12-01(日本時間)に固定する。</li>
 *   <li>拒否の文言は仕様が定めていないので検証しない。Problem Details の type と、直すべき項目(field)を検証する。</li>
 * </ul>
 *
 * <p>稟議の起案(step 7、8、A4、A8、A10、BR-005、BR-006 の確定、BR-010)は未実装(Issue #31)のため、ここには無い。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC015FormFacilityApiTest.Config.class)
class UC015FormFacilityApiTest {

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

    // テストデータ(R__uc015_form_facility.sql)
    private static final long LEAD = 9001;
    private static final long INVESTOR_A = 9002; // 応諾額 100,000,000
    private static final long INVESTOR_B = 9003; // 応諾額 50,000,000
    private static final long INVESTOR_C = 9004; // 招待中(応諾していない)
    private static final long LEAD_USER = 9101;
    private static final long LEAD_ADMIN = 9102; // 業務ユーザーではない
    private static final long LEAD_RETIRED = 9103; // 無効
    private static final long OTHER_BANK_USER = 9104;
    private static final long DEAL_NEW = 9201;
    private static final long DEAL_NO_INVESTOR = 9202;
    private static final long DEAL_DRAFT = 9203; // ファシリティ 9301、version 3
    private static final long DEAL_FIXED = 9204;
    private static final long DEAL_UNDER_APPROVAL = 9205;
    private static final long DEAL_WITHDRAWN = 9206;
    private static final long DEAL_SCREENING = 9207;
    private static final String TODAY = "2026-12-01";
    private static final String YESTERDAY = "2026-11-30";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-015")
    void shows_the_accepted_investors_and_their_total_when_formation_starts() {
        MvcTestResult result = start(DEAL_NEW, LEAD_USER);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.dealId").asNumber().isEqualTo(9201);
        json.extractingPath("$.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.blockedReason").isNull();
        // BR-001: 招待中の出資者 C は示さない
        json.extractingPath("$.investors[*].organizationId").asArray()
                .containsExactly(9002, 9003);
        json.extractingPath("$.investors[*].organizationName").asArray()
                .containsExactly("UC015 出資者A", "UC015 出資者B");
        json.extractingPath("$.leadOrganizationName").asString().isEqualTo("UC015 リード銀行");
        json.extractingPath("$.investors[0].commitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(100_000_000d));
        json.extractingPath("$.investors[1].commitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(50_000_000d));
        json.extractingPath("$.totalAcceptedAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(150_000_000d));
        json.extractingPath("$.facility").isNull();
        json.extractingPath("$.participationFingerprint").asString().isNotBlank();
    }

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-001", "BR-002", "BR-008", "BR-009"})
    void registers_the_facility_under_formation_with_the_decided_share_pie() {
        String fingerprint = fingerprint(DEAL_NEW);

        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "80000000", INVESTOR_B, "50000000"), "20000000", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.dealId").asNumber().isEqualTo(9201);
        json.extractingPath("$.status").asString().isEqualTo("DRAFT");
        // BR-008: 融資案件の通貨
        json.extractingPath("$.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.startDate").asString().isEqualTo("2027-01-04");
        json.extractingPath("$.endDate").asString().isEqualTo("2027-12-30");
        // BR-002: コミットメント額はシェアパイの合計
        json.extractingPath("$.commitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(150_000_000d));
        assertThat(shares(DEAL_NEW)).containsExactlyInAnyOrderEntriesOf(Map.of(
                INVESTOR_A, 80_000_000d, INVESTOR_B, 50_000_000d, LEAD, 20_000_000d));
        json.extractingPath("$.shares[*].organizationName").asArray()
                .containsExactlyInAnyOrder("UC015 出資者A", "UC015 出資者B", "UC015 リード銀行");

        // 事後条件: 組成を始め直すと、組成中のファシリティと決めた持分が示される(A3)
        var view = assertThat(start(DEAL_NEW, LEAD_USER)).bodyJson();
        view.extractingPath("$.facility.status").asString().isEqualTo("DRAFT");
        view.extractingPath("$.facility.commitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(150_000_000d));
        view.extractingPath("$.investors[0].shareAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(80_000_000d));
        view.extractingPath("$.leadCommitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(20_000_000d));
    }

    // ---------------------------------------------------------------- BR-001、BR-009: 持分

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-009"})
    void accepts_a_share_equal_to_the_accepted_commitment() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        assertThat(shares(DEAL_NEW)).containsEntry(INVESTOR_A, 100_000_000d);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-009"})
    void rejects_a_share_above_the_accepted_commitment() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000001", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9002]");
        assertNoFacility(DEAL_NEW);
        // 失敗時の事後条件: 出資者の参加の回答は変わらない
        assertThat(participants(DEAL_NEW)).containsExactly(
                "9002:ACCEPTED:100000000", "9003:ACCEPTED:50000000", "9004:INVITED:null");
    }

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-001", "BR-009"})
    void leaves_an_investor_with_a_zero_share_out_of_the_pie() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "0"), "0", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        assertThat(shares(DEAL_NEW)).containsOnlyKeys(INVESTOR_A);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-009"})
    void rejects_a_share_below_zero() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "-1"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9003]");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-001"})
    void rejects_a_share_for_an_investor_who_has_not_accepted() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000", INVESTOR_C, "10000000"), "0",
                "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9004]");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-001"})
    void rejects_a_pie_without_any_share_above_zero() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "0", INVESTOR_B, "0"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares");
        assertNoFacility(DEAL_NEW);
    }

    // ---------------------------------------------------------------- BR-001: リード銀行の額

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-001"})
    void puts_the_lead_bank_into_the_pie_with_a_commitment_above_zero() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "0", INVESTOR_B, "0"), "1", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        assertThat(shares(DEAL_NEW)).containsExactlyEntriesOf(Map.of(LEAD, 1d));
    }

    // ---------------------------------------------------------------- A5: 空と上限

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない")
    void rejects_an_empty_share() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "null", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9002]");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない")
    void rejects_a_share_left_out_for_an_accepted_investor() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9003]");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない")
    void rejects_an_empty_lead_commitment() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "null", "2027-01-04", "2027-12-30");

        assertInvalid(result, "leadCommitmentAmount");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-002"})
    void accepts_a_commitment_total_at_the_upper_limit() {
        // 999,999,999,999,999 = 100,000,000 + 50,000,000 + 999,999,849,999,999
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "999999849999999",
                "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.commitmentAmount").asNumber().satisfies(n ->
                assertThat(n.longValue()).isEqualTo(999_999_999_999_999L));
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-002"})
    void rejects_a_commitment_total_above_the_upper_limit() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "999999850000000",
                "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない")
    void rejects_a_lead_commitment_above_the_upper_limit() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "0", INVESTOR_B, "0"), "1000000000000000", "2027-01-04", "2027-12-30");

        assertInvalid(result, "leadCommitmentAmount");
        assertNoFacility(DEAL_NEW);
    }

    // ---------------------------------------------------------------- NFR-002: 原子性

    /**
     * ファシリティを登録した後、シェアパイの書き込みで失敗させ、どちらも残らないことを確かめる。
     * テストのトランザクションの外で動かす(本番と同じく、サービスのトランザクションがロールバックする)。
     */
    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-002"})
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void leaves_no_partial_update_when_writing_the_share_pie_fails() {
        String fingerprint = fingerprint(DEAL_NEW);
        jdbc.execute("""
                create or replace function facility.uc015_fail_share() returns trigger language plpgsql as $$
                begin raise exception 'injected failure for UC-015 NFR-002'; end $$
                """);
        jdbc.execute("create trigger uc015_fail_share before insert on facility.facility_share"
                + " for each row execute function facility.uc015_fail_share()");
        try {
            form(DEAL_NEW, LEAD_USER, fingerprint, null,
                    Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

            assertNoFacility(DEAL_NEW);
            assertThat(shares(DEAL_NEW)).isEmpty();
        } finally {
            jdbc.execute("drop trigger if exists uc015_fail_share on facility.facility_share");
            jdbc.execute("drop function if exists facility.uc015_fail_share()");
            jdbc.update("delete from facility.facility_share where facility_id in"
                    + " (select id from facility.facility where deal_id = ?)", DEAL_NEW);
            jdbc.update("delete from facility.facility where deal_id = ?", DEAL_NEW);
        }
    }

    // ---------------------------------------------------------------- C-013: 円単位の整数

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            requirements = {"C-013"})
    void rejects_a_share_that_is_not_a_whole_yen() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "99999999.5", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertInvalid(result, "investorShares[9002]");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            requirements = {"C-013"})
    void rejects_a_lead_commitment_that_is_not_a_whole_yen() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "0", INVESTOR_B, "0"), "0.5", "2027-01-04", "2027-12-30");

        assertInvalid(result, "leadCommitmentAmount");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", requirements = {"C-013"})
    void accepts_a_whole_yen_written_with_decimal_zeros() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000.00", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatusOk();
        assertThat(shares(DEAL_NEW)).containsEntry(INVESTOR_A, 100_000_000d);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-001"})
    void rejects_a_lead_commitment_below_zero() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "-1", "2027-01-04", "2027-12-30");

        assertInvalid(result, "leadCommitmentAmount");
        assertNoFacility(DEAL_NEW);
    }

    // ---------------------------------------------------------------- BR-003: 引き出せる期間

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-003"})
    void accepts_a_period_from_today_that_ends_the_next_day() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", TODAY, "2026-12-02");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.startDate").asString().isEqualTo(TODAY);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-003"})
    void rejects_a_period_that_starts_yesterday() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", YESTERDAY, "2027-12-30");

        assertInvalid(result, "startDate");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-003"})
    void rejects_a_period_that_ends_on_its_first_day() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-01-04");

        assertInvalid(result, "endDate");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A5: 持分、引き出せる期間、リード銀行の額が正しくない",
            businessRules = {"BR-003"})
    void rejects_an_empty_period_and_shows_every_field_to_correct() {
        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000001", INVESTOR_B, "50000000"), "0", null, null);

        assertInvalid(result, "investorShares[9002]", "startDate", "endDate");
        assertNoFacility(DEAL_NEW);
    }

    // ---------------------------------------------------------------- A1、A2、A3

    @Test
    @UseCase(id = "UC-015", scenario = "A1: 参加を応諾した出資者がいない")
    void shows_that_no_investor_has_accepted_and_refuses_to_form() {
        assertThat(start(DEAL_NO_INVESTOR, LEAD_USER)).bodyJson()
                .extractingPath("$.blockedReason").asString().isEqualTo("NO_ACCEPTED_INVESTOR");

        MvcTestResult result = form(DEAL_NO_INVESTOR, LEAD_USER, fingerprint(DEAL_NO_INVESTOR), null,
                Map.of(), "10000000", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_NO_INVESTOR);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A2: 確定したか稟議中のファシリティがある", businessRules = {"BR-006"})
    void shows_a_fixed_facility_and_does_not_change_it() {
        var view = assertThat(start(DEAL_FIXED, LEAD_USER)).bodyJson();
        view.extractingPath("$.blockedReason").asString().isEqualTo("FACILITY_LOCKED");
        view.extractingPath("$.facility.status").asString().isEqualTo("FIXED");

        MvcTestResult result = form(DEAL_FIXED, LEAD_USER, fingerprint(DEAL_FIXED), 5,
                Map.of(INVESTOR_A, "90000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(shares(DEAL_FIXED)).containsExactlyEntriesOf(Map.of(INVESTOR_A, 100_000_000d));
        // 失敗時の事後条件: FIXED のファシリティも、出資者の参加の回答も変わらない
        assertThat(participants(DEAL_FIXED)).containsExactly("9002:ACCEPTED:100000000");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A2: 確定したか稟議中のファシリティがある", businessRules = {"BR-007"})
    void shows_a_facility_under_approval_and_does_not_change_it() {
        var view = assertThat(start(DEAL_UNDER_APPROVAL, LEAD_USER)).bodyJson();
        view.extractingPath("$.blockedReason").asString().isEqualTo("FACILITY_LOCKED");
        view.extractingPath("$.facility.underApproval").asBoolean().isTrue();

        MvcTestResult result = form(DEAL_UNDER_APPROVAL, LEAD_USER, fingerprint(DEAL_UNDER_APPROVAL), 2,
                Map.of(INVESTOR_A, "90000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(shares(DEAL_UNDER_APPROVAL)).containsExactlyEntriesOf(Map.of(INVESTOR_A, 100_000_000d));
        assertThat(facilityPeriod(DEAL_UNDER_APPROVAL)).containsExactly("2027-01-04", "2027-12-30");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A3: 組成中のファシリティを直す", businessRules = {"BR-004"})
    void shows_the_current_shares_of_the_facility_under_formation_and_revises_it() {
        var view = assertThat(start(DEAL_DRAFT, LEAD_USER)).bodyJson();
        view.extractingPath("$.blockedReason").isNull();
        view.extractingPath("$.facility.status").asString().isEqualTo("DRAFT");
        view.extractingPath("$.facility.startDate").asString().isEqualTo("2027-01-04");
        view.extractingPath("$.facility.endDate").asString().isEqualTo("2027-12-30");
        view.extractingPath("$.facility.version").asNumber().isEqualTo(3);
        view.extractingPath("$.investors[0].shareAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(80_000_000d));
        view.extractingPath("$.investors[1].shareAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(0d));
        view.extractingPath("$.leadCommitmentAmount").asNumber().satisfies(n ->
                assertThat(n.doubleValue()).isEqualTo(20_000_000d));

        MvcTestResult result = form(DEAL_DRAFT, LEAD_USER, fingerprint(DEAL_DRAFT), 3,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-02-01", "2028-01-31");

        assertThat(result).hasStatusOk();
        // BR-004: 同じファシリティを直す(二つ目を作らない)
        assertThat(result).bodyJson().extractingPath("$.id").asNumber().isEqualTo(9301);
        assertThat(result).bodyJson().extractingPath("$.version").asNumber().isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from facility.facility where deal_id = ?",
                Integer.class, DEAL_DRAFT)).isEqualTo(1);
        assertThat(shares(DEAL_DRAFT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                INVESTOR_A, 100_000_000d, INVESTOR_B, 50_000_000d));
        assertThat(facilityPeriod(DEAL_DRAFT)).containsExactly("2027-02-01", "2028-01-31");
    }

    // ---------------------------------------------------------------- A6

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            requirements = {"NFR-003"})
    void registers_nothing_when_an_accepted_commitment_changed_after_formation_started() {
        String fingerprint = fingerprint(DEAL_NEW);
        // 組成を始めた後に、別の操作で出資者 B の応諾額が変わる
        jdbc.update("update syndicate.deal_participant set commitment_amount = 60000000 where id = 9402");

        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/concurrent-change");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            requirements = {"NFR-003"})
    void registers_nothing_when_an_investor_accepted_after_formation_started() {
        String fingerprint = fingerprint(DEAL_NEW);
        // 組成を始めた後に、別の操作で出資者 C が応諾する
        jdbc.update("update syndicate.deal_participant set status = 'ACCEPTED', commitment_amount = 10000000"
                + " where id = 9403");

        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/concurrent-change");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            requirements = {"NFR-003"})
    void does_not_overwrite_a_facility_another_operation_revised() {
        String fingerprint = fingerprint(DEAL_DRAFT);
        // 組成を始めた後に、別の担当者がファシリティを直す
        jdbc.update("update facility.facility set version = 4 where id = 9301");

        MvcTestResult result = form(DEAL_DRAFT, LEAD_USER, fingerprint, 3,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/concurrent-change");
        assertThat(shares(DEAL_DRAFT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                INVESTOR_A, 80_000_000d, LEAD, 20_000_000d));
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            requirements = {"NFR-003"})
    void does_not_overwrite_a_facility_another_operation_registered() {
        String fingerprint = fingerprint(DEAL_NEW);
        // 組成を始めた後に、別の担当者がファシリティを登録する
        MvcTestResult first = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "90000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");
        assertThat(first).hasStatusOk();

        MvcTestResult second = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "70000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(second, 409, "/problems/concurrent-change");
        assertThat(shares(DEAL_NEW)).containsEntry(INVESTOR_A, 90_000_000d);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            businessRules = {"BR-007"}, requirements = {"NFR-003"})
    void does_not_change_a_facility_put_under_approval_after_formation_started() {
        String fingerprint = fingerprint(DEAL_DRAFT);
        // 組成を始めた後に、別の担当者が組成の稟議にかける
        jdbc.update("update facility.facility set approval_request_id = 8003, version = 4 where id = 9301");

        MvcTestResult result = form(DEAL_DRAFT, LEAD_USER, fingerprint, 3,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertThat(result).hasStatus(409);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(shares(DEAL_DRAFT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                INVESTOR_A, 80_000_000d, LEAD, 20_000_000d));
    }

    // ---------------------------------------------------------------- A9 と前提条件

    @Test
    @UseCase(id = "UC-015", scenario = "A9: 組成の間に融資案件が取り下げられた")
    void registers_nothing_when_the_deal_was_withdrawn_after_formation_started() {
        String fingerprint = fingerprint(DEAL_NEW);
        jdbc.update("update syndicate.deal set status = 'WITHDRAWN' where id = ?", DEAL_NEW);

        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A9: 組成の間に融資案件が取り下げられた")
    void registers_nothing_when_the_deal_was_declined_after_formation_started() {
        String fingerprint = fingerprint(DEAL_NEW);
        jdbc.update("update syndicate.deal set status = 'DECLINED' where id = ?", DEAL_NEW);

        MvcTestResult result = form(DEAL_NEW, LEAD_USER, fingerprint, null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A9: 組成の間に融資案件が取り下げられた")
    void shows_that_a_withdrawn_deal_cannot_be_formed() {
        assertThat(start(DEAL_WITHDRAWN, LEAD_USER)).bodyJson()
                .extractingPath("$.blockedReason").asString().isEqualTo("DEAL_CLOSED");
    }

    @Test
    @UseCase(id = "UC-015")
    void refuses_to_form_a_deal_whose_screening_is_not_approved() {
        // 前提条件: 借り手審査の稟議が承認されている(融資案件が組成準備中)
        assertThat(start(DEAL_SCREENING, LEAD_USER)).bodyJson()
                .extractingPath("$.blockedReason").asString().isEqualTo("DEAL_NOT_PREPARING");

        MvcTestResult result = form(DEAL_SCREENING, LEAD_USER, fingerprint(DEAL_SCREENING), null,
                Map.of(INVESTOR_A, "100000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_SCREENING);
    }

    // ---------------------------------------------------------------- NFR-007: アクセス

    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-007"})
    void hides_the_deal_from_a_user_of_another_bank() {
        assertProblem(start(DEAL_NEW, OTHER_BANK_USER), 404, "/problems/not-found");

        MvcTestResult result = form(DEAL_NEW, OTHER_BANK_USER, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 404, "/problems/not-found");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-007"})
    void returns_not_found_for_an_unknown_deal() {
        assertProblem(start(999_999, LEAD_USER), 404, "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-007"})
    void forbids_a_lead_bank_user_without_the_business_role() {
        assertProblem(start(DEAL_NEW, LEAD_ADMIN), 403, "/problems/forbidden");

        MvcTestResult result = form(DEAL_NEW, LEAD_ADMIN, fingerprint(DEAL_NEW), null,
                Map.of(INVESTOR_A, "100000000", INVESTOR_B, "50000000"), "0", "2027-01-04", "2027-12-30");

        assertProblem(result, 403, "/problems/forbidden");
        assertNoFacility(DEAL_NEW);
    }

    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-007"})
    void rejects_a_request_without_a_valid_user() {
        assertProblem(mvc.get().uri("/api/deals/{id}/facility-formation", DEAL_NEW).exchange(),
                401, "/problems/unauthenticated");
        assertProblem(start(DEAL_NEW, LEAD_RETIRED), 401, "/problems/unauthenticated");
    }

    // ---------------------------------------------------------------- 入力の形

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった",
            requirements = {"NFR-003"})
    void rejects_a_request_without_the_participation_fingerprint() {
        // 参加の回答の指紋が無いと、組成を始めた後の変化(A6)を確かめられないので受け付けない
        MvcTestResult result = mvc.put().uri("/api/deals/{id}/facility", DEAL_NEW)
                .header("X-Acting-User", String.valueOf(LEAD_USER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"investorShares": [], "leadCommitmentAmount": 1,
                         "startDate": "2027-01-04", "endDate": "2027-12-30"}
                        """)
                .exchange();

        assertThat(result).hasStatus(400);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertNoFacility(DEAL_NEW);
    }

    // ---------------------------------------------------------------- step 7・8: 組成の稟議を起案する

    private static final long LEAD_MANAGER = 9111; // 課長、規則の1段目の既定
    private static final long LEAD_DIRECTOR = 9112; // 部長、規則の2段目(既定なし)

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-005"})
    void proposes_the_formation_request_with_the_route_of_the_matching_rule() {
        MvcTestResult result = mvc.get().uri("/api/deals/{id}/facility/approval-proposal", DEAL_DRAFT)
                .header("X-Acting-User", String.valueOf(LEAD_USER)).exchange();

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.facilityId").asNumber().isEqualTo(9301);
        json.extractingPath("$.facilityVersion").asNumber().isEqualTo(3);
        json.extractingPath("$.routeRuleId").asNumber().isEqualTo(9501);
        json.extractingPath("$.title").asString().isEqualTo("UC015 借り手 組成中のファシリティあり ファシリティ組成");
        json.extractingPath("$.steps[*].kind").asArray().containsExactly("MAIN", "MAIN");
        json.extractingPath("$.steps[0].userId").asNumber().isEqualTo(9111);
        json.extractingPath("$.steps[1].userId").isNull();
        json.extractingPath("$.steps[1].candidates[*].userId").asArray().containsExactly(9112);
        assertThat(count("workflow.approval_request")).isZero();
    }

    @Test
    @UseCase(id = "UC-015", businessRules = {"BR-005", "BR-007", "BR-010"})
    void puts_the_facility_under_approval_and_the_deal_in_formation() {
        MvcTestResult result = submitFormationRequest(DEAL_DRAFT, LEAD_USER, 3, LEAD_DIRECTOR);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("IN_APPROVAL");
        Long requestId = jdbc.queryForObject("select approval_request_id from facility.facility where id = 9301",
                Long.class);
        assertThat(requestId).isNotNull();
        // BR-010: 組成準備中 → 組成中
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("FORMING");
        // BR-005: 経路属性はコミットメント額(クレジットスコアは借り手審査 UC-009 ができてから、#31)
        assertThat(jdbc.queryForList("select name, value from workflow.approval_attribute where request_id = ?",
                requestId))
                .extracting(row -> row.get("name") + "=" + ((java.math.BigDecimal) row.get("value"))
                        .stripTrailingZeros().toPlainString())
                .containsExactly("amount=100000000");
        assertThat(jdbc.queryForList("select name, value from workflow.approval_condition where request_id = ?",
                requestId))
                .extracting(row -> row.get("name") + "=" + row.get("value"))
                .containsExactlyInAnyOrder("currency=JPY", "start_date=2027-01-04", "end_date=2027-12-30",
                        "shares=9001=20000000;9002=80000000");
        // step 8: 組成を開くと、ファシリティは稟議にかかっていて直せない(BR-007)
        var view = assertThat(start(DEAL_DRAFT, LEAD_USER)).bodyJson();
        view.extractingPath("$.blockedReason").asString().isEqualTo("FACILITY_LOCKED");
        view.extractingPath("$.facility.underApproval").asBoolean().isTrue();
        // UC-024 step 9: メイントラックの最初の承認者に依頼が届く
        assertThat(jdbc.queryForList("select recipient_id from notification.notice", Long.class))
                .containsExactly(LEAD_MANAGER);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A10: 起案の前に融資案件が取り下げられた", businessRules = {"BR-010"})
    void discards_the_facility_when_the_deal_was_withdrawn_before_drafting() {
        jdbc.update("update syndicate.deal set status = 'WITHDRAWN' where id = ?", DEAL_DRAFT);

        MvcTestResult result = submitFormationRequest(DEAL_DRAFT, LEAD_USER, 3, LEAD_DIRECTOR);

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_DRAFT);
        assertThat(count("workflow.approval_request")).isZero();
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった", requirements = {"NFR-003"})
    void does_not_draft_a_request_for_a_facility_changed_since_the_proposal() {
        MvcTestResult result = submitFormationRequest(DEAL_DRAFT, LEAD_USER, 2, LEAD_DIRECTOR);

        assertProblem(result, 409, "/problems/concurrent-change");
        assertThat(count("workflow.approval_request")).isZero();
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("PREPARING");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A2: 確定したか稟議中のファシリティがある", businessRules = {"BR-007"})
    void does_not_draft_a_second_request_for_a_facility_under_approval() {
        MvcTestResult result = submitFormationRequest(DEAL_UNDER_APPROVAL, LEAD_USER, 2, LEAD_DIRECTOR);

        assertProblem(result, 409, "/problems/business-rule");
        assertThat(count("workflow.approval_request")).isZero();
    }

    @Test
    @UseCase(id = "UC-015")
    void needs_a_facility_under_formation_before_drafting() {
        MvcTestResult result = mvc.get().uri("/api/deals/{id}/facility/approval-proposal", DEAL_NEW)
                .header("X-Acting-User", String.valueOf(LEAD_USER)).exchange();

        assertProblem(result, 409, "/problems/business-rule");
    }

    @Test
    @UseCase(id = "UC-015")
    void returns_the_fields_the_approval_route_needs_corrected() {
        // 部長の段を空のまま申請する(UC-024 A5)
        MvcTestResult result = submitFormationRequest(DEAL_DRAFT, LEAD_USER, 3, null);

        assertInvalid(result, "steps[1]");
        assertThat(count("workflow.approval_request")).isZero();
    }

    @Test
    @UseCase(id = "UC-015", requirements = {"NFR-007"})
    void hides_the_formation_request_from_other_banks_and_non_business_users() {
        assertProblem(submitFormationRequest(DEAL_DRAFT, OTHER_BANK_USER, 3, LEAD_DIRECTOR), 404, "/problems/not-found");
        assertProblem(submitFormationRequest(DEAL_DRAFT, LEAD_ADMIN, 3, LEAD_DIRECTOR), 403, "/problems/forbidden");
        assertThat(count("workflow.approval_request")).isZero();
    }

    // ---------------------------------------------------------------- A11: 差し戻された組成の稟議を再申請する

    @Test
    @UseCase(id = "UC-015", scenario = "A11: 差し戻された組成の稟議を再申請する",
            businessRules = {"BR-005", "BR-007", "BR-010"})
    void resubmits_the_sent_back_formation_request_with_the_revised_facility() {
        long requestId = submitAndSendBack();
        // A3: 差し戻されたファシリティを直す(出資者 A を 9千万円、リード銀行を 1千万円に)
        MvcTestResult revised = form(DEAL_DRAFT, LEAD_USER, fingerprint(DEAL_DRAFT), facilityVersion(),
                Map.of(INVESTOR_A, "90000000", INVESTOR_B, "0"), "10000000", "2027-01-04", "2027-12-30");
        assertThat(revised).hasStatusOk();

        // UC-028 step 2〜4: 差し戻された稟議と前の回の判断、新しい回の経路の案
        MvcTestResult proposal = proposeResubmission(DEAL_DRAFT, LEAD_USER);
        assertThat(proposal).hasStatusOk();
        var json = assertThat(proposal).bodyJson();
        json.extractingPath("$.requestId").asNumber().isEqualTo((int) requestId);
        json.extractingPath("$.round").asNumber().isEqualTo(1);
        json.extractingPath("$.title").asString().isEqualTo("組成の稟議");
        json.extractingPath("$.body").asString().isEqualTo("本文");
        json.extractingPath("$.previousSteps[*].decision").asArray().containsExactly("SENT_BACK", "SKIPPED");
        json.extractingPath("$.previousSteps[0].comment").asString().isEqualTo("持分を見直してください");
        json.extractingPath("$.routeRuleId").asNumber().isEqualTo(9501);
        json.extractingPath("$.steps[*].kind").asArray().containsExactly("MAIN", "MAIN");

        MvcTestResult result = resubmit(DEAL_DRAFT, LEAD_USER, jsonInt(proposal, "$.facilityVersion"), requestId,
                jsonInt(proposal, "$.requestVersion"));

        // step 8: 融資案件は組成中、ファシリティは稟議にかかっている(BR-007、BR-010)
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.requestId").asNumber().isEqualTo((int) requestId);
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("IN_APPROVAL");
        assertThat(jdbc.queryForObject("select approval_request_id from facility.facility where id = 9301",
                Long.class)).isEqualTo(requestId);
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("FORMING");
        // UC-028: 同じ稟議の回 2。前の回の段は残る
        assertThat(jdbc.queryForObject("select round from workflow.approval_request where id = ?", Integer.class,
                requestId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from workflow.approval_step where request_id = ? and round = 1",
                Integer.class, requestId)).isEqualTo(2);
        // BR-005: 経路属性と条件は、直したファシリティの値
        assertThat(jdbc.queryForList("select name, value from workflow.approval_condition where request_id = ?",
                requestId))
                .extracting(row -> row.get("name") + "=" + row.get("value"))
                .contains("shares=9001=10000000;9002=90000000");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A11: 差し戻された組成の稟議を再申請する")
    void refuses_to_resubmit_when_no_formation_request_was_sent_back() {
        MvcTestResult result = proposeResubmission(DEAL_DRAFT, LEAD_USER);

        // UC-028 A1: 差し戻された稟議がない
        assertProblem(result, 409, "/problems/approval-not-allowed");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("NOT_SENT_BACK");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A6: 組成の間に参加の回答かファシリティが変わった", requirements = {"NFR-003"})
    void does_not_resubmit_for_a_facility_changed_since_the_proposal() {
        long requestId = submitAndSendBack();
        MvcTestResult proposal = proposeResubmission(DEAL_DRAFT, LEAD_USER);
        int shownFacilityVersion = jsonInt(proposal, "$.facilityVersion");
        assertThat(form(DEAL_DRAFT, LEAD_USER, fingerprint(DEAL_DRAFT), shownFacilityVersion,
                Map.of(INVESTOR_A, "90000000", INVESTOR_B, "0"), "10000000", "2027-01-04", "2027-12-30"))
                .hasStatusOk();

        MvcTestResult result = resubmit(DEAL_DRAFT, LEAD_USER, shownFacilityVersion, requestId,
                jsonInt(proposal, "$.requestVersion"));

        assertProblem(result, 409, "/problems/concurrent-change");
        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                requestId)).isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("PREPARING");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A10: 起案の前に融資案件が取り下げられた", businessRules = {"BR-010"})
    void discards_the_facility_when_the_deal_was_withdrawn_before_resubmitting() {
        long requestId = submitAndSendBack();
        MvcTestResult proposal = proposeResubmission(DEAL_DRAFT, LEAD_USER);
        jdbc.update("update syndicate.deal set status = 'WITHDRAWN' where id = ?", DEAL_DRAFT);

        MvcTestResult result = resubmit(DEAL_DRAFT, LEAD_USER, jsonInt(proposal, "$.facilityVersion"), requestId,
                jsonInt(proposal, "$.requestVersion"));

        assertProblem(result, 409, "/problems/business-rule");
        assertNoFacility(DEAL_DRAFT);
        assertThat(jdbc.queryForObject("select round from workflow.approval_request where id = ?", Integer.class,
                requestId)).isEqualTo(1);
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A11: 差し戻された組成の稟議を再申請する", requirements = {"NFR-007"})
    void hides_the_resubmission_from_other_banks_and_non_business_users() {
        submitAndSendBack();

        assertProblem(proposeResubmission(DEAL_DRAFT, OTHER_BANK_USER), 404, "/problems/not-found");
        assertProblem(proposeResubmission(DEAL_DRAFT, LEAD_ADMIN), 403, "/problems/forbidden");
    }

    // ---------------------------------------------------------------- A4: 否決された組成の稟議を起案し直す

    @Test
    @UseCase(id = "UC-015", scenario = "A4: 否決された組成の稟議を起案し直す",
            businessRules = {"BR-005", "BR-006", "BR-007", "BR-010"})
    void redrafts_the_rejected_formation_request_after_the_facility_was_revised() {
        long rejectedId = submitAndDecide("REJECT", "条件が合わない");
        // A3: 否決されたファシリティを直す(出資者 A を 9千万円、リード銀行を 1千万円に)
        assertThat(form(DEAL_DRAFT, LEAD_USER, fingerprint(DEAL_DRAFT), facilityVersion(),
                Map.of(INVESTOR_A, "90000000", INVESTOR_B, "0"), "10000000", "2027-01-04", "2027-12-30"))
                .hasStatusOk();

        // UC-029 step 2〜5: 否決された稟議と、変えた条件、承認経路の案
        MvcTestResult proposal = proposeRedraft(DEAL_DRAFT, LEAD_USER);
        assertThat(proposal).hasStatusOk();
        var json = assertThat(proposal).bodyJson();
        json.extractingPath("$.rejectedRequestId").asNumber().isEqualTo((int) rejectedId);
        json.extractingPath("$.rejectedSteps[0].decision").asString().isEqualTo("REJECTED");
        json.extractingPath("$.rejectedSteps[0].comment").asString().isEqualTo("条件が合わない");
        json.extractingPath("$.rejectedConditions.shares").asString().isEqualTo("9001=20000000;9002=80000000");
        json.extractingPath("$.changedConditions").asArray().containsExactly("shares");
        json.extractingPath("$.routeRuleId").asNumber().isEqualTo(9501);

        MvcTestResult result = redraft(DEAL_DRAFT, LEAD_USER, jsonInt(proposal, "$.facilityVersion"), rejectedId);

        // step 8: 新しい稟議で、融資案件は組成中、ファシリティはその稟議にかかっている(BR-007、BR-010)
        assertThat(result).hasStatus(201);
        long newId = jsonInt(result, "$.requestId");
        assertThat(newId).isNotEqualTo(rejectedId);
        assertThat(jdbc.queryForObject("select redrafted_from_id from workflow.approval_request where id = ?",
                Long.class, newId)).isEqualTo(rejectedId);
        assertThat(jdbc.queryForObject("select approval_request_id from facility.facility where id = 9301",
                Long.class)).isEqualTo(newId);
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("FORMING");
        // 否決された稟議はそのまま
        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                rejectedId)).isEqualTo("REJECTED");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A4: 否決された組成の稟議を起案し直す", businessRules = {"BR-005"})
    void refuses_to_redraft_a_formation_request_whose_facility_was_not_changed() {
        submitAndDecide("REJECT", "条件が合わない");

        // UC-029 A2: ファシリティを直していないので、稟議の条件(持分・期間・通貨)が同じ
        MvcTestResult result = proposeRedraft(DEAL_DRAFT, LEAD_USER);

        assertProblem(result, 409, "/problems/approval-not-allowed");
        assertThat(result).bodyJson().extractingPath("$.reason").asString().isEqualTo("SAME_CONDITIONS");
    }

    @Test
    @UseCase(id = "UC-015", scenario = "A4: 否決された組成の稟議を起案し直す", requirements = {"NFR-007"})
    void hides_the_redraft_from_other_banks_and_non_business_users() {
        submitAndDecide("REJECT", "条件が合わない");

        assertProblem(proposeRedraft(DEAL_DRAFT, OTHER_BANK_USER), 404, "/problems/not-found");
        assertProblem(proposeRedraft(DEAL_DRAFT, LEAD_ADMIN), 403, "/problems/forbidden");
    }

    private MvcTestResult proposeRedraft(long dealId, long userId) {
        return mvc.get().uri("/api/deals/{id}/facility/approval-redraft-proposal", dealId)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    private MvcTestResult redraft(long dealId, long userId, int facilityVersion, long rejectedRequestId) {
        return mvc.post().uri("/api/deals/{id}/facility/approval-redraft", dealId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"facilityVersion": %d, "rejectedRequestId": %d,
                         "routeRuleId": 9501, "routeRuleVersion": 0, "title": "条件を変えた組成の稟議", "body": "本文",
                         "steps": [{"kind": "MAIN", "order": 1, "userId": 9111},
                                   {"kind": "MAIN", "order": 2, "userId": 9112}]}
                        """.formatted(facilityVersion, rejectedRequestId))
                .exchange();
    }

    /** DEAL_DRAFT の組成の稟議を申請し、課長が decision で判断する。融資案件は組成準備中に戻る。稟議の id を返す。 */
    private long submitAndDecide(String decision, String comment) {
        assertThat(submitFormationRequest(DEAL_DRAFT, LEAD_USER, 3, LEAD_DIRECTOR)).hasStatus(201);
        long requestId = jdbc.queryForObject("select approval_request_id from facility.facility where id = 9301",
                Long.class);
        int version = jdbc.queryForObject("select version from workflow.approval_request where id = ?",
                Integer.class, requestId);
        assertThat(mvc.post().uri("/api/approval-requests/{id}/decisions", requestId)
                .header("X-Acting-User", String.valueOf(LEAD_MANAGER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"decision": "%s", "comment": "%s", "viewedVersion": %d}
                        """.formatted(decision, comment, version))
                .exchange()).hasStatusOk();
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("PREPARING");
        return requestId;
    }

    /** DEAL_DRAFT の組成の稟議を申請し、課長が差し戻す。融資案件は組成準備中に戻る。稟議の id を返す。 */
    private long submitAndSendBack() {
        assertThat(submitFormationRequest(DEAL_DRAFT, LEAD_USER, 3, LEAD_DIRECTOR)).hasStatus(201);
        long requestId = jdbc.queryForObject("select approval_request_id from facility.facility where id = 9301",
                Long.class);
        int version = jdbc.queryForObject("select version from workflow.approval_request where id = ?",
                Integer.class, requestId);
        assertThat(mvc.post().uri("/api/approval-requests/{id}/decisions", requestId)
                .header("X-Acting-User", String.valueOf(LEAD_MANAGER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"decision": "SEND_BACK", "comment": "持分を見直してください", "viewedVersion": %d}
                        """.formatted(version))
                .exchange()).hasStatusOk();
        assertThat(jdbc.queryForObject("select status from syndicate.deal where id = ?", String.class, DEAL_DRAFT))
                .isEqualTo("PREPARING");
        return requestId;
    }

    private int facilityVersion() {
        return jdbc.queryForObject("select version from facility.facility where id = 9301", Integer.class);
    }

    private MvcTestResult proposeResubmission(long dealId, long userId) {
        return mvc.get().uri("/api/deals/{id}/facility/approval-resubmission-proposal", dealId)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    private MvcTestResult resubmit(long dealId, long userId, int facilityVersion, long requestId, int requestVersion) {
        return mvc.post().uri("/api/deals/{id}/facility/approval-resubmission", dealId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"facilityVersion": %d, "requestId": %d, "requestVersion": %d,
                         "routeRuleId": 9501, "routeRuleVersion": 0, "title": "直した組成の稟議", "body": "本文",
                         "steps": [{"kind": "MAIN", "order": 1, "userId": 9111},
                                   {"kind": "MAIN", "order": 2, "userId": 9112}]}
                        """.formatted(facilityVersion, requestId, requestVersion))
                .exchange();
    }

    private static int jsonInt(MvcTestResult result, String path) {
        try {
            return com.jayway.jsonpath.JsonPath.read(
                    result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), path);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult submitFormationRequest(long dealId, long userId, int facilityVersion, Long director) {
        return mvc.post().uri("/api/deals/{id}/facility/approval-request", dealId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"facilityVersion": %d, "routeRuleId": 9501, "routeRuleVersion": 0,
                         "title": "組成の稟議", "body": "本文",
                         "steps": [{"kind": "MAIN", "order": 1, "userId": 9111},
                                   {"kind": "MAIN", "order": 2, "userId": %s}]}
                        """.formatted(facilityVersion, director))
                .exchange();
    }

    /**
     * このテストの利用組織(9001)の行の数。テストデータのマイグレーションはどのテストにも入るので、
     * 他のユースケースのテストデータを数えないように絞る。
     */
    private int count(String table) {
        String scoped = switch (table) {
            case "workflow.approval_request" -> table + " where organization_id = 9001";
            case "workflow.approval_step" -> table + " s join workflow.approval_request r on r.id = s.request_id"
                    + " where r.organization_id = 9001";
            case "notification.notice" -> table + " n join organization.app_user u on u.id = n.recipient_id"
                    + " where u.organization_id = 9001";
            default -> table;
        };
        return jdbc.queryForObject("select count(*) from " + scoped, Integer.class);
    }

    // ---------------------------------------------------------------- helpers

    private MvcTestResult start(long dealId, long userId) {
        return mvc.get().uri("/api/deals/{id}/facility-formation", dealId)
                .header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    private String fingerprint(long dealId) {
        MvcTestResult result = start(dealId, LEAD_USER);
        assertThat(result).hasStatusOk();
        try {
            return com.jayway.jsonpath.JsonPath.read(
                    result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8),
                    "$.participationFingerprint");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult form(long dealId, long userId, String fingerprint, Integer facilityVersion,
            Map<Long, String> investorShares, String leadAmount, String startDate, String endDate) {
        String shares = investorShares.entrySet().stream()
                .map(e -> "{\"organizationId\": %d, \"amount\": %s}".formatted(e.getKey(), e.getValue()))
                .collect(java.util.stream.Collectors.joining(", ", "[", "]"));
        String body = """
                {"participationFingerprint": "%s", "facilityVersion": %s, "investorShares": %s,
                 "leadCommitmentAmount": %s, "startDate": %s, "endDate": %s}
                """.formatted(fingerprint, facilityVersion, shares, leadAmount, quoted(startDate), quoted(endDate));
        return mvc.put().uri("/api/deals/{id}/facility", dealId)
                .header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").asString().isEqualTo(type);
    }

    private void assertInvalid(MvcTestResult result, String... fields) {
        assertProblem(result, 400, "/problems/invalid-input");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder((Object[]) fields);
    }

    private void assertNoFacility(long dealId) {
        assertThat(jdbc.queryForObject("select count(*) from facility.facility where deal_id = ?",
                Integer.class, dealId)).isZero();
    }

    /** 融資案件の出資者の参加の回答を「利用組織:状態:応諾額」で、利用組織の順に。 */
    private List<String> participants(long dealId) {
        return jdbc.query("""
                select organization_id, status, commitment_amount from syndicate.deal_participant
                where deal_id = ? order by organization_id
                """, (rs, n) -> rs.getLong(1) + ":" + rs.getString(2) + ":" + rs.getString(3), dealId);
    }

    private Map<Long, Double> shares(long dealId) {
        Map<Long, Double> shares = new java.util.LinkedHashMap<>();
        jdbc.query("""
                select s.organization_id, s.amount from facility.facility_share s
                join facility.facility f on f.id = s.facility_id where f.deal_id = ?
                """, rs -> {
            shares.put(rs.getLong(1), rs.getBigDecimal(2).doubleValue());
        }, dealId);
        return shares;
    }

    private List<String> facilityPeriod(long dealId) {
        return jdbc.queryForObject("select start_date, end_date from facility.facility where deal_id = ?",
                (rs, n) -> List.of(rs.getDate(1).toLocalDate().toString(), rs.getDate(2).toLocalDate().toString()),
                dealId);
    }
}
