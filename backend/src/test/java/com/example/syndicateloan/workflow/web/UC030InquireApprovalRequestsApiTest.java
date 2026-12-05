package com.example.syndicateloan.workflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.usecase.UseCase;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-030 稟議を照会する: API の層のテスト(結合層)。テストデータは R__uc030_inquire_approval_requests.sql。
 * 拒否の文言は仕様が定めていないので、種類を検証する。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC030InquireApprovalRequestsApiTest.Config.class)
class UC030InquireApprovalRequestsApiTest {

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

    // テストデータ(R__uc030_inquire_approval_requests.sql)
    static final long DRAFTER = 3101;
    static final long CONSULTEE = 3102;
    static final long APPROVER = 3103;
    static final long REPORTER = 3104;
    static final long OUTSIDER = 3105; // 同じ利用組織の業務ユーザーだが、どの稟議にも関わっていない
    static final long FORMER_APPROVER = 3106; // 3202 の回 1 にだけ段がある
    static final long ORG_ADMIN = 3107;
    static final long OTHER_BANK = 3110;
    static final long OPERATIONS_ADMIN = 3190; // 運営 SPC の運用管理者

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    // ---------------------------------------------------------------- 一覧(step 1、2)

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-003"})
    void lists_the_requests_the_user_is_involved_in_newest_submission_first() {
        var json = assertThat(list(DRAFTER, "")).bodyJson();

        // BR-003: 申請の日時の新しい順。再申請した 3202 は再申請の日時(11-28)で並ぶ
        json.extractingPath("$[*].id").asArray().containsExactly(3204, 3202, 3205, 3203, 3201);
        json.extractingPath("$[4].title").asString().isEqualTo("承認済の稟議");
        json.extractingPath("$[4].subjectType").asString().isEqualTo("UC030_TYPE");
        json.extractingPath("$[4].status").asString().isEqualTo("APPROVED");
        json.extractingPath("$[4].drafterName").asString().isEqualTo("起案者");
        json.extractingPath("$[4].submittedAt").asString().isEqualTo("2026-11-20T10:00:00");
        json.extractingPath("$[4].decidedAt").asString().isEqualTo("2026-11-21T15:00:00");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-001"})
    void lists_only_the_requests_where_the_user_has_a_step_in_any_round() {
        // 報告先は 3201・3202・3203 の段にいるが、再起案の 3204 と差し戻された 3205 にはいない
        assertThat(list(REPORTER, "")).bodyJson().extractingPath("$[*].id").asArray()
                .containsExactly(3202, 3203, 3201);
        // 前の回にだけ段があった稟議も、関わった稟議
        assertThat(list(FORMER_APPROVER, "")).bodyJson().extractingPath("$[*].id").asArray()
                .containsExactly(3202);
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-003"})
    void filters_by_status_and_subject_type() {
        assertThat(list(DRAFTER, "?status=REJECTED")).bodyJson().extractingPath("$[*].id").asArray()
                .containsExactly(3203);
        assertThat(list(DRAFTER, "?subjectType=UC030_OTHER")).bodyJson().extractingPath("$[*].id").asArray()
                .containsExactly(3204, 3203);
        assertThat(list(DRAFTER, "?status=IN_CONSULTATION&subjectType=UC030_OTHER")).bodyJson()
                .extractingPath("$[*].id").asArray().containsExactly(3204);
    }

    @Test
    @UseCase(id = "UC-030", scenario = "A1: 照会できる稟議がない", businessRules = {"BR-001"})
    void shows_an_empty_list_when_there_is_nothing_to_inquire() {
        assertThat(list(OUTSIDER, "")).bodyJson().extractingPath("$").asArray().isEmpty();
        assertThat(list(ORG_ADMIN, "")).bodyJson().extractingPath("$").asArray().isEmpty();
        // 絞り込みに合う稟議がない
        assertThat(list(REPORTER, "?status=DRAFT")).bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-002"},
            requirements = {"NFR-007"})
    void lists_no_request_of_another_organization() {
        assertThat(list(OTHER_BANK, "")).bodyJson().extractingPath("$[*].id").asArray().containsExactly(3206);
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-003"})
    void rejects_an_unknown_status() {
        assertThat(list(DRAFTER, "?status=UNKNOWN")).hasStatus(400);
    }

    // ---------------------------------------------------------------- 詳細(step 3〜5)

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-004"})
    void shows_the_request_and_every_round_as_recorded() {
        var json = assertThat(history(3202, APPROVER)).bodyJson();

        json.extractingPath("$.title").asString().isEqualTo("再申請した稟議");
        json.extractingPath("$.subjectType").asString().isEqualTo("UC030_TYPE");
        // 再申請した稟議の申請の日時は、再申請の日時
        json.extractingPath("$.submittedAt").asString().isEqualTo("2026-11-28T10:00:00");
        json.extractingPath("$.status").asString().isEqualTo("IN_APPROVAL");
        json.extractingPath("$.round").asNumber().isEqualTo(2);
        json.extractingPath("$.rounds[*].round").asArray().containsExactly(1, 2);
        // 回 1: 前の回の承認者が差し戻し、その回の報告先は報告されなかった
        json.extractingPath("$.rounds[0].steps[*].decision").asArray().containsExactly("SENT_BACK", "NOT_REPORTED");
        json.extractingPath("$.rounds[0].steps[0].actorName").asString().isEqualTo("前の回の承認者");
        json.extractingPath("$.rounds[0].steps[0].comment").asString().isEqualTo("根拠を足してください");
        json.extractingPath("$.rounds[0].steps[0].decidedAt").asString().isEqualTo("2026-11-27T12:00:00");
        json.extractingPath("$.rounds[0].steps[0].positionName").asString().isEqualTo("課長");
        // 回 2: 判断待ち。進んでいる回の報告先は、まだ判断待ち
        json.extractingPath("$.rounds[1].steps[*].decision").asArray().containsExactly("PENDING", "PENDING");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-004"})
    void shows_the_report_step_of_the_current_round_ended_by_a_send_back_as_not_reported() {
        // 3205 は今の回が差し戻しで終わり、再申請されていない(差し戻された状態)
        var json = assertThat(history(3205, APPROVER)).bodyJson();

        json.extractingPath("$.status").asString().isEqualTo("DRAFT");
        json.extractingPath("$.rounds[0].steps[*].decision").asArray().containsExactly("SENT_BACK", "NOT_REPORTED");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-004"})
    void shows_when_the_reportee_confirmed_the_report() {
        // まだ確認していない報告先の段と、報告先でない段には、確認の日時がない
        var before = assertThat(history(3201, DRAFTER)).bodyJson();
        before.extractingPath("$.rounds[0].steps[2].kind").asString().isEqualTo("REPORT");
        before.extractingPath("$.rounds[0].steps[2].confirmedAt").isNull();
        before.extractingPath("$.rounds[0].steps[1].confirmedAt").isNull();

        // UC-027 で報告先が確認すると、その日時を示す
        jdbc.update("update workflow.approval_step set confirmed_at = timestamp '2026-11-22 09:30:00' where id = 3303");

        assertThat(history(3201, DRAFTER)).bodyJson().extractingPath("$.rounds[0].steps[2].confirmedAt").asString()
                .isEqualTo("2026-11-22T09:30:00");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-004"})
    void shows_the_contents_of_an_approved_request() {
        var json = assertThat(history(3201, REPORTER)).bodyJson();

        json.extractingPath("$.body").asString().isEqualTo("本文");
        json.extractingPath("$.subjectRef").asString().isEqualTo("deal:1");
        json.extractingPath("$.drafterName").asString().isEqualTo("起案者");
        json.extractingPath("$.attributes.amount").asNumber()
                .satisfies(n -> assertThat(n.longValue()).isEqualTo(120000000L));
        json.extractingPath("$.conditions.currency").asString().isEqualTo("JPY");
        json.extractingPath("$.decidedAt").asString().isEqualTo("2026-11-21T15:00:00");
        json.extractingPath("$.rounds[0].steps[*].decision").asArray()
                .containsExactly("APPROVED", "APPROVED", "NOTIFIED");
        json.extractingPath("$.rounds[0].steps[0].comment").asString().isEqualTo("異議なし");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-004", "BR-005"})
    void links_a_rejected_request_and_its_redraft() {
        var rejected = assertThat(history(3203, APPROVER)).bodyJson();
        // BR-004: 否決で終わった回の報告先は、報告されなかった
        rejected.extractingPath("$.rounds[0].steps[*].decision").asArray().containsExactly("REJECTED", "NOT_REPORTED");
        rejected.extractingPath("$.redraftedToId").asNumber().isEqualTo(3204);
        rejected.extractingPath("$.redraftedFromId").isNull();

        assertThat(history(3204, APPROVER)).bodyJson().extractingPath("$.redraftedFromId").asNumber()
                .isEqualTo(3203);
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-005"})
    void hides_a_linked_request_the_user_cannot_inquire() {
        // 報告先は否決の 3203 には関わったが、再起案の 3204 には関わっていない
        assertThat(history(3203, REPORTER)).bodyJson().extractingPath("$.redraftedToId").isNull();
    }

    @Test
    @UseCase(id = "UC-030", scenario = "A2: 稟議が見つからない", businessRules = {"BR-001", "BR-002"},
            requirements = {"NFR-007"})
    void hides_requests_of_other_organizations_and_requests_the_user_is_not_involved_in() {
        assertProblem(history(3201, OUTSIDER), 404, "/problems/not-found");
        assertProblem(history(3201, OTHER_BANK), 404, "/problems/not-found");
        assertProblem(history(3206, DRAFTER), 404, "/problems/not-found");
        assertProblem(history(999_999, DRAFTER), 404, "/problems/not-found");
        // Failure Postconditions: 照会に失敗しても、稟議は変わらない
        assertThat(jdbc.queryForObject("select version from workflow.approval_request where id = 3201",
                Integer.class)).isEqualTo(3);
    }

    @Test
    @UseCase(id = "UC-030", scenario = "A2: 稟議が見つからない", businessRules = {"BR-002"},
            requirements = {"NFR-008"})
    void shows_no_request_to_an_operations_admin_of_the_operating_company() {
        assertThat(list(OPERATIONS_ADMIN, "")).bodyJson().extractingPath("$").asArray().isEmpty();
        assertProblem(history(3201, OPERATIONS_ADMIN), 404, "/problems/not-found");
    }

    @Test
    @UseCase(id = "UC-030", scenario = "Main Success Scenario", businessRules = {"BR-006"})
    void changes_nothing_and_leaves_notices_unread() {
        jdbc.update("""
                insert into notification.notice (recipient_id, kind, subject_ref, message, created_at)
                values (3103, 'APPROVAL_REQUESTED', 'approval-request:3202', '承認の依頼', timestamp '2026-11-28 10:00:00')""");

        assertThat(list(APPROVER, "")).hasStatusOk();
        assertThat(history(3202, APPROVER)).hasStatusOk();

        assertThat(jdbc.queryForObject("select read_at from notification.notice where subject_ref ="
                + " 'approval-request:3202' and recipient_id = 3103", java.sql.Timestamp.class)).isNull();
        assertThat(jdbc.queryForObject("select version from workflow.approval_request where id = 3202",
                Integer.class)).isEqualTo(2);
    }

    MvcTestResult list(long userId, String query) {
        return mvc.get().uri("/api/approval-requests" + query)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    MvcTestResult history(long requestId, long userId) {
        return mvc.get().uri("/api/approval-requests/{id}/history", requestId)
                .header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").asString().isEqualTo(type);
    }
}
