package com.example.syndicateloan.workflow.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.example.syndicateloan.usecase.UseCase;
import com.example.syndicateloan.workflow.domain.ApprovalRequestRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-027 稟議の報告を確認する: API の層のテスト(結合層)。テストデータは R__uc027_confirm_report.sql。
 * 今は 2026-12-01 09:00(日本時間)。拒否の文言は仕様が定めていないので、種類を検証する。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC027ConfirmReportApiTest.Config.class)
class UC027ConfirmReportApiTest {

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

    // テストデータ(R__uc027_confirm_report.sql)
    static final long DRAFTER = 2711;
    static final long APPROVER = 2712;
    static final long REPORTEE = 2713;
    static final long OTHER_REPORTEE = 2714;
    static final long FORMER_REPORTEE = 2715; // 2722 の回 1(差し戻しで終わった回)にだけ報告先の段がある
    static final long OUTSIDER = 2716;
    static final long OPERATIONS_ADMIN = 2790;

    static final long APPROVED = 2721;
    static final long APPROVED_IN_ROUND_2 = 2722;
    static final long IN_APPROVAL = 2723;
    static final long OTHER_BANKS = 2724;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoSpyBean
    ApprovalRequestRepository requests;

    // ---------------------------------------------------------------- 開く(step 1、2)

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-001"})
    void opens_an_approved_request_with_its_report_still_to_confirm() {
        var json = assertThat(report(APPROVED, REPORTEE)).bodyJson();

        json.extractingPath("$.title").asString().isEqualTo("承認済の稟議");
        json.extractingPath("$.body").asString().isEqualTo("本文です");
        json.extractingPath("$.subjectType").asString().isEqualTo("UC027_TYPE");
        json.extractingPath("$.subjectRef").asString().isEqualTo("deal:1");
        json.extractingPath("$.drafterName").asString().isEqualTo("起案者");
        json.extractingPath("$.attributes.amount").asNumber()
                .satisfies(n -> assertThat(n.longValue()).isEqualTo(300000000L));
        json.extractingPath("$.conditions.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.status").asString().isEqualTo("APPROVED");
        json.extractingPath("$.decidedAt").asString().isEqualTo("2026-11-21T15:00:00");
        json.extractingPath("$.round").asNumber().isEqualTo(1);
        json.extractingPath("$.steps[*].decision").asArray().containsExactly("APPROVED", "NOTIFIED", "NOTIFIED");
        json.extractingPath("$.steps[0].actorName").asString().isEqualTo("最終決裁者");
        json.extractingPath("$.steps[0].comment").asString().isEqualTo("承認します");
        json.extractingPath("$.steps[0].decidedAt").asString().isEqualTo("2026-11-21T15:00:00");
        // まだ確認していない
        json.extractingPath("$.confirmable").asBoolean().isTrue();
        json.extractingPath("$.confirmedAt").isNull();
    }

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-001"})
    void shows_the_round_that_was_approved_after_a_resubmission() {
        var json = assertThat(report(APPROVED_IN_ROUND_2, REPORTEE)).bodyJson();

        json.extractingPath("$.round").asNumber().isEqualTo(2);
        json.extractingPath("$.steps[*].decision").asArray().containsExactly("APPROVED", "NOTIFIED");
        json.extractingPath("$.confirmable").asBoolean().isTrue();
    }

    // ---------------------------------------------------------------- 確認する(step 3〜5)

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-002"})
    void confirms_the_report_and_records_the_time() {
        MvcTestResult result = confirm(APPROVED, REPORTEE);

        assertThat(result).hasStatusOk();
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.alreadyConfirmed").asBoolean().isFalse();
        json.extractingPath("$.report.confirmedAt").asString().isEqualTo("2026-12-01T09:00:00");
        json.extractingPath("$.report.confirmable").asBoolean().isFalse();
        json.extractingPath("$.report.title").asString().isEqualTo("承認済の稟議");
        assertThat(confirmedAt(2732)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
        // もう一人の報告先の確認は変わらない
        assertThat(confirmedAt(2733)).isNull();
        // BR-002: 稟議の状態とバージョン、段の判断と報告の日時は変わらない
        assertThat(jdbc.queryForObject("select status || ':' || version from workflow.approval_request where id = ?",
                String.class, APPROVED)).isEqualTo("APPROVED:2");
        assertThat(jdbc.queryForObject("select decision || ':' || decided_at from workflow.approval_step where id = 2732",
                String.class)).isEqualTo("NOTIFIED:2026-11-21 15:00:00");
        assertThat(jdbc.queryForObject("select comment from workflow.approval_step where id = 2731", String.class))
                .isEqualTo("承認します");
    }

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-001"})
    void confirms_the_report_of_the_round_that_was_approved() {
        assertThat(confirm(APPROVED_IN_ROUND_2, REPORTEE)).hasStatusOk();

        assertThat(confirmedAt(2744)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
    }

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-005", "BR-007"})
    void sends_no_notice_and_leaves_the_report_notice_unread() {
        jdbc.update("""
                insert into notification.notice (recipient_id, kind, subject_ref, message, created_at)
                values (2713, 'REPORTED', 'approval-request:2721', '報告', timestamp '2026-11-21 15:00:00')""");

        assertThat(confirm(APPROVED, REPORTEE)).hasStatusOk();

        // BR-005: 起案者にも誰にも、お知らせは届かない
        assertThat(jdbc.queryForObject("select count(*) from notification.notice where recipient_id between 2711 and 2720",
                Integer.class)).isEqualTo(1);
        // BR-007: 確認しても、報告のお知らせは既読にならない
        assertThat(jdbc.queryForObject("select read_at from notification.notice where recipient_id = 2713",
                Timestamp.class)).isNull();
    }

    @Test
    @UseCase(id = "UC-027", scenario = "Main Success Scenario", businessRules = {"BR-007"})
    void opening_the_report_notice_does_not_confirm_the_report() {
        long notice = jdbc.queryForObject("""
                insert into notification.notice (recipient_id, kind, subject_ref, message, created_at)
                values (2713, 'REPORTED', 'approval-request:2721', '報告', timestamp '2026-11-21 15:00:00')
                returning id""", Long.class);

        assertThat(mvc.post().uri("/api/notices/{id}/open", notice).header("X-Acting-User", String.valueOf(REPORTEE))
                .exchange()).hasStatusOk();

        assertThat(confirmedAt(2732)).isNull();
    }

    // ---------------------------------------------------------------- A1: 稟議が見つからない

    @Test
    @UseCase(id = "UC-027", scenario = "A1: 稟議が見つからない", businessRules = {"BR-006"},
            requirements = {"NFR-007"})
    void hides_unknown_requests_other_banks_requests_and_requests_the_user_is_not_involved_in() {
        assertProblem(report(999_999, REPORTEE), 404, "/problems/not-found");
        assertProblem(report(OTHER_BANKS, REPORTEE), 404, "/problems/not-found");
        assertProblem(report(APPROVED, OUTSIDER), 404, "/problems/not-found");
        assertProblem(confirm(OTHER_BANKS, REPORTEE), 404, "/problems/not-found");
        assertProblem(confirm(APPROVED, OUTSIDER), 404, "/problems/not-found");
        assertThat(confirmedAt(2756)).isNull();
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A1: 稟議が見つからない", businessRules = {"BR-006"},
            requirements = {"NFR-008"})
    void shows_no_request_to_an_operations_admin_of_the_operating_company() {
        assertProblem(report(APPROVED, OPERATIONS_ADMIN), 404, "/problems/not-found");
        assertProblem(confirm(APPROVED, OPERATIONS_ADMIN), 404, "/problems/not-found");
    }

    // ---------------------------------------------------------------- A2: 確認する報告がない

    @Test
    @UseCase(id = "UC-027", scenario = "A2: 確認する報告がない", businessRules = {"BR-001"})
    void has_no_report_to_confirm_before_the_request_is_approved() {
        var json = assertThat(report(IN_APPROVAL, REPORTEE)).bodyJson();
        json.extractingPath("$.status").asString().isEqualTo("IN_APPROVAL");
        json.extractingPath("$.confirmable").asBoolean().isFalse();
        json.extractingPath("$.confirmedAt").isNull();

        assertProblem(confirm(IN_APPROVAL, REPORTEE), 409, "/problems/report-not-confirmable");
        assertThat(confirmedAt(2752)).isNull();
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A2: 確認する報告がない", businessRules = {"BR-001"})
    void has_no_report_to_confirm_for_a_reportee_of_an_earlier_round_only() {
        assertThat(report(APPROVED_IN_ROUND_2, FORMER_REPORTEE)).bodyJson().extractingPath("$.confirmable")
                .asBoolean().isFalse();

        assertProblem(confirm(APPROVED_IN_ROUND_2, FORMER_REPORTEE), 409, "/problems/report-not-confirmable");
        assertThat(confirmedAt(2742)).isNull();
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A2: 確認する報告がない", businessRules = {"BR-001"})
    void has_no_report_to_confirm_for_the_drafter_or_an_approver() {
        assertThat(report(APPROVED, DRAFTER)).bodyJson().extractingPath("$.confirmable").asBoolean().isFalse();
        assertProblem(confirm(APPROVED, DRAFTER), 409, "/problems/report-not-confirmable");
        assertProblem(confirm(APPROVED, APPROVER), 409, "/problems/report-not-confirmable");
        assertThat(jdbc.queryForObject("select count(*) from workflow.approval_step where request_id = ?"
                + " and confirmed_at is not null", Integer.class, APPROVED)).isZero();
        // 失敗しても、稟議と承認経路の段は変わらない
        assertThat(jdbc.queryForObject("select status || ':' || version from workflow.approval_request where id = ?",
                String.class, APPROVED)).isEqualTo("APPROVED:2");
        assertThat(jdbc.queryForList("select decision || ':' || decided_at || ':' || coalesce(comment, '')"
                + " from workflow.approval_step where request_id = ? order by id", String.class, APPROVED))
                .containsExactly("APPROVED:2026-11-21 15:00:00:承認します", "NOTIFIED:2026-11-21 15:00:00:",
                        "NOTIFIED:2026-11-21 15:00:00:");
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A2: 確認する報告がない", businessRules = {"BR-001"})
    void the_database_refuses_a_confirmation_on_a_step_that_is_not_a_reported_report_step() {
        assertThatThrownBy(() -> jdbc.update(
                "update workflow.approval_step set confirmed_at = timestamp '2026-12-01 09:00:00' where id = 2731"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------------------------------------------------------------- A3、A5: すでに確認した

    @Test
    @UseCase(id = "UC-027", scenario = "A3: すでに確認した", businessRules = {"BR-003"})
    void shows_the_time_of_a_report_already_confirmed() {
        jdbc.update("update workflow.approval_step set confirmed_at = timestamp '2026-11-30 10:00:00' where id = 2732");

        var json = assertThat(report(APPROVED, REPORTEE)).bodyJson();
        json.extractingPath("$.confirmable").asBoolean().isFalse();
        json.extractingPath("$.confirmedAt").asString().isEqualTo("2026-11-30T10:00:00");
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A5: 確認の間に、別の操作で確認された", businessRules = {"BR-003"})
    void keeps_the_first_time_when_the_report_is_confirmed_again() {
        jdbc.update("update workflow.approval_step set confirmed_at = timestamp '2026-11-30 10:00:00' where id = 2732");

        var json = assertThat(confirm(APPROVED, REPORTEE)).bodyJson();
        json.extractingPath("$.alreadyConfirmed").asBoolean().isTrue();
        json.extractingPath("$.report.confirmedAt").asString().isEqualTo("2026-11-30T10:00:00");
        assertThat(confirmedAt(2732)).isEqualTo(Timestamp.valueOf("2026-11-30 10:00:00"));
    }

    @Test
    @UseCase(id = "UC-027", scenario = "A5: 確認の間に、別の操作で確認された", businessRules = {"BR-003"},
            requirements = {"NFR-003"})
    void keeps_the_time_recorded_by_another_operation_between_opening_and_confirming() {
        // 開いた後、記録する直前に、同じ報告先の別の操作が確認を記録する
        doAnswer(invocation -> {
            jdbc.update("update workflow.approval_step set confirmed_at = timestamp '2026-12-01 08:59:00'"
                    + " where id = 2732");
            return invocation.callRealMethod();
        }).when(requests).confirmReport(anyLong(), anyLong(), any());

        var json = assertThat(confirm(APPROVED, REPORTEE)).bodyJson();

        json.extractingPath("$.alreadyConfirmed").asBoolean().isTrue();
        json.extractingPath("$.report.confirmedAt").asString().isEqualTo("2026-12-01T08:59:00");
        assertThat(confirmedAt(2732)).isEqualTo(Timestamp.valueOf("2026-12-01 08:59:00"));
    }

    // ---------------------------------------------------------------- A4: 確認をやめる

    @Test
    @UseCase(id = "UC-027", scenario = "A4: 報告先が確認をやめる", businessRules = {"BR-004"})
    void records_nothing_when_the_reportee_only_reads_the_report() {
        assertThat(report(APPROVED, REPORTEE)).hasStatusOk();

        assertThat(confirmedAt(2732)).isNull();
        // BR-004: 確認しなくても、稟議は承認済のまま
        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                APPROVED)).isEqualTo("APPROVED");
    }

    // ---------------------------------------------------------------- helpers

    MvcTestResult report(long requestId, long userId) {
        return mvc.get().uri("/api/approval-requests/{id}/report", requestId)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    MvcTestResult confirm(long requestId, long userId) {
        return mvc.post().uri("/api/approval-requests/{id}/report/confirmation", requestId)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    Timestamp confirmedAt(long stepId) {
        return jdbc.queryForObject("select confirmed_at from workflow.approval_step where id = ?", Timestamp.class,
                stepId);
    }

    void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").asString().isEqualTo(type);
    }
}
