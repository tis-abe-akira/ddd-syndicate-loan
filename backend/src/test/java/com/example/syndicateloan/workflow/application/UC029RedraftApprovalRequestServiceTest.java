package com.example.syndicateloan.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.example.syndicateloan.notification.domain.NoticeRepository;
import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.usecase.UseCase;
import com.example.syndicateloan.workflow.ApprovalConcurrentChangeException;
import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import com.example.syndicateloan.workflow.ApprovalForbiddenException;
import com.example.syndicateloan.workflow.ApprovalNotAllowedException;
import com.example.syndicateloan.workflow.ApprovalNotAllowedException.Reason;
import com.example.syndicateloan.workflow.ApprovalRequests;
import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ApprovalSubject;
import com.example.syndicateloan.workflow.ApprovalView;
import com.example.syndicateloan.workflow.InvalidApprovalDraftException;
import com.example.syndicateloan.workflow.InvalidApprovalDraftException.DraftError;
import com.example.syndicateloan.workflow.ProposedRoute.Candidate;
import com.example.syndicateloan.workflow.ProposedRoute.ProposedStep;
import com.example.syndicateloan.workflow.Redraft;
import com.example.syndicateloan.workflow.RedraftProposal;
import com.example.syndicateloan.workflow.StepKind;
import com.example.syndicateloan.workflow.SubmittedApproval;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-029 否決された稟議を再起案する: サービスの層のテスト(この use case の結合層、Layers: Service)。
 *
 * <ul>
 *   <li>公開 API {@link ApprovalRequests} → jOOQ → Testcontainers の PostgreSQL。お知らせ(notification)も本物。</li>
 *   <li>テストデータは {@code src/test/resources/db/migration/R__uc029_redraft_approval_request.sql}。</li>
 *   <li>各テストはトランザクションの中で動き、終わるとロールバックする。申請の日時は 2026-12-01 09:00(日本時間)。</li>
 *   <li>拒否の文言は仕様が定めていないので検証しない。理由の種類と、直すべき項目(field)を検証する。</li>
 * </ul>
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Import(UC029RedraftApprovalRequestServiceTest.Config.class)
class UC029RedraftApprovalRequestServiceTest {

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

    // テストデータ(R__uc029_redraft_approval_request.sql)
    private static final ActingUser DRAFTER = user(5101);
    private static final ActingUser ANOTHER_DRAFTER = user(5102); // 否決された稟議の起案者ではない
    private static final ActingUser ADMIN = new ActingUser(5105, 5001, Set.of("ORG_ADMIN"));
    private static final long MANAGER = 5103;
    private static final long REVIEWER = 5104;
    private static final long DIRECTOR = 5106;
    private static final long REJECTED = 5201; // deal:1 の否決(currency=JPY、term_months=36)
    private static final BigDecimal AMOUNT = new BigDecimal("50000000");

    @Autowired
    private ApprovalRequests approvals;

    @Autowired
    private JdbcTemplate jdbc;

    /** お知らせの記録は本物を包んだスパイ。失敗させたいテストだけが失敗させる。 */
    @MockitoSpyBean
    private NoticeRepository noticeRepository;

    // ---------------------------------------------------------------- Main success scenario

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario", businessRules = {"BR-002", "BR-006", "BR-007"})
    void shows_the_rejected_request_the_changed_conditions_and_a_route() {
        RedraftProposal proposal = approvals.proposeRedraft(subject("deal:1", "48"), DRAFTER);

        // step 2: 否決された稟議と、各段の判断とコメント、稟議の条件
        ApprovalView rejected = proposal.rejected();
        assertThat(rejected.id()).isEqualTo(REJECTED);
        assertThat(rejected.status()).isEqualTo(ApprovalStatus.REJECTED);
        assertThat(rejected.steps()).extracting(ApprovalView.Step::decision, ApprovalView.Step::comment)
                .containsExactly(tuple("APPROVED", "異議なし"), tuple("REJECTED", "条件が合わない"),
                        tuple("SKIPPED", null));
        assertThat(rejected.conditions()).containsExactlyInAnyOrderEntriesOf(
                Map.of("currency", "JPY", "term_months", "36"));
        // step 3: 変えた条件
        assertThat(proposal.changedConditions()).containsExactly("term_months");
        // step 4、5: 規則の案と、業務が決めた件名の案(BR-007)
        assertThat(proposal.route().routeRuleId()).isEqualTo(5501);
        assertThat(proposal.route().title()).isEqualTo("業務の件名の案");
        assertThat(proposal.route().steps()).extracting(ProposedStep::kind, ProposedStep::userId)
                .containsExactly(tuple(StepKind.CONSULTATION, REVIEWER), tuple(StepKind.MAIN, MANAGER),
                        tuple(StepKind.MAIN, null));
        // 再起案を始めただけでは何も登録しない(A7)
        assertThat(count()).isEqualTo(7);
        assertThat(notices()).isEmpty();
    }

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario",
            businessRules = {"BR-004", "BR-005", "BR-007", "BR-008", "BR-010"}, requirements = {"NFR-009"})
    void redrafts_a_new_request_linked_to_the_rejected_one_by_another_business_user() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, ANOTHER_DRAFTER);

        // BR-004: 否決(08:59)の直後でも再起案できる。BR-005: 否決された稟議の起案者でなくてもよい
        SubmittedApproval submitted = approvals.redraft(redraft(subject, proposal, "直した稟議",
                defaultSteps()), ANOTHER_DRAFTER);

        assertThat(submitted.requestId()).isNotEqualTo(REJECTED);
        assertThat(submitted.status()).isEqualTo(ApprovalStatus.IN_CONSULTATION);
        // step 11: 申請した稟議の承認経路。既定のない部長の段は差し替えた段と分かる
        assertThat(submitted.steps()).extracting(SubmittedApproval.Step::kind, SubmittedApproval.Step::userId,
                        SubmittedApproval.Step::autoAssigned)
                .containsExactly(tuple(StepKind.CONSULTATION, REVIEWER, true), tuple(StepKind.MAIN, MANAGER, true),
                        tuple(StepKind.MAIN, DIRECTOR, false));
        Map<String, Object> request = jdbc.queryForMap("select * from workflow.approval_request where id = ?",
                submitted.requestId());
        // step 9、BR-010: 新しい稟議を再起案の元に結び付け、起案者と日時を記録する。回は 1(BR-007)
        assertThat(request).containsEntry("redrafted_from_id", REJECTED)
                .containsEntry("drafter_id", 5102L)
                .containsEntry("title", "直した稟議")
                .containsEntry("body", "本文")
                .containsEntry("subject_type", "UC029_TYPE")
                .containsEntry("subject_ref", "deal:1")
                .containsEntry("route_rule_id", 5501L)
                .containsEntry("round", 1)
                .containsEntry("status", "IN_CONSULTATION")
                .containsEntry("submitted_at", Timestamp.valueOf("2026-12-01 09:00:00"));
        assertThat(jdbc.queryForList("select name || '=' || value from workflow.approval_condition"
                + " where request_id = ? order by name", String.class, submitted.requestId()))
                .containsExactly("currency=JPY", "term_months=48");
        assertThat(jdbc.queryForObject("select value from workflow.approval_attribute where request_id = ?"
                + " and name = 'amount'", BigDecimal.class, submitted.requestId())).isEqualByComparingTo(AMOUNT);
        assertThat(jdbc.queryForList("select decision || ':' || auto_assigned from workflow.approval_step"
                + " where request_id = ? order by id", String.class, submitted.requestId()))
                .containsExactly("PENDING:true", "PENDING:true", "PENDING:false");
        // BR-008: 合議先の全員に判断の依頼
        assertThat(notices()).containsExactly(REVIEWER + ":CONSULTATION_REQUESTED");
        // 否決された稟議と、その段の判断とコメントは変わらない
        assertThat(jdbc.queryForObject("select status from workflow.approval_request where id = ?", String.class,
                REJECTED)).isEqualTo("REJECTED");
        assertThat(jdbc.queryForList("select decision || ':' || coalesce(comment, '') from workflow.approval_step"
                + " where request_id = ? order by id", String.class, REJECTED))
                .containsExactly("APPROVED:異議なし", "REJECTED:条件が合わない", "SKIPPED:");
    }

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario", businessRules = {"BR-002"})
    void counts_a_condition_added_by_name_as_a_change() {
        ApprovalSubject subject = new ApprovalSubject("UC029_TYPE", "deal:1", "業務の件名の案",
                Map.of("amount", AMOUNT), Map.of("currency", "JPY", "term_months", "36", "rate", "1.5"));

        assertThat(approvals.proposeRedraft(subject, DRAFTER).changedConditions()).containsExactly("rate");
    }

    // ---------------------------------------------------------------- A1、A2、A3

    @Test
    @UseCase(id = "UC-029", scenario = "A1: 最後の稟議が否決されていない", businessRules = {"BR-001"})
    void tells_what_to_do_when_the_latest_request_is_not_rejected() {
        assertReason(() -> approvals.proposeRedraft(subject("deal:2", "48"), DRAFTER), Reason.SENT_BACK, 5202L);
        assertReason(() -> approvals.proposeRedraft(subject("deal:3", "48"), DRAFTER), Reason.IN_PROGRESS, 5203L);
        assertReason(() -> approvals.proposeRedraft(subject("deal:4", "48"), DRAFTER), Reason.NOT_REJECTED, 5204L);
        assertReason(() -> approvals.proposeRedraft(subject("deal:9", "48"), DRAFTER), Reason.NOT_REJECTED, null);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A1: 最後の稟議が否決されていない", requirements = {"NFR-007"})
    void does_not_reveal_a_rejected_request_of_another_organization() {
        // deal:5 には他行(5002)の否決された稟議 5205 があるが、起案者の利用組織には無い
        assertReason(() -> approvals.proposeRedraft(subject("deal:5", "48"), DRAFTER), Reason.NOT_REJECTED, null);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A2: 稟議の条件が変わっていない", businessRules = {"BR-002"})
    void refuses_a_redraft_that_changes_only_the_title_body_route_or_attributes() {
        // 条件は否決された稟議と同じで、件名の案と経路属性(金額)だけが違う
        ApprovalSubject subject = new ApprovalSubject("UC029_TYPE", "deal:1", "別の件名",
                Map.of("amount", new BigDecimal("80000000")), Map.of("currency", "JPY", "term_months", "36"));

        assertReason(() -> approvals.proposeRedraft(subject, DRAFTER), Reason.SAME_CONDITIONS, REJECTED);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A3: 合う承認経路の規則がない", businessRules = {"BR-006"})
    void refuses_to_redraft_when_no_rule_matches() {
        ApprovalSubject subject = new ApprovalSubject("UC029_LIMITED", "deal:8", "業務の件名の案",
                Map.of("amount", new BigDecimal("200000000")), Map.of("currency", "JPY", "term_months", "48"));

        assertReason(() -> approvals.proposeRedraft(subject, DRAFTER), Reason.NO_ROUTE_RULE, null);
    }

    // ---------------------------------------------------------------- BR-003

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario", businessRules = {"BR-003"})
    void compares_with_the_latest_rejection_only() {
        // deal:6 は 5206(期間 36)が否決され、期間 48 の再起案 5207 もまた否決された
        assertReason(() -> approvals.proposeRedraft(subject("deal:6", "48"), DRAFTER), Reason.SAME_CONDITIONS, 5207L);
        // 最初の否決と同じ期間 36 でも、直前の否決(48)とは違うので再起案できる
        RedraftProposal proposal = approvals.proposeRedraft(subject("deal:6", "36"), DRAFTER);
        assertThat(proposal.rejected().id()).isEqualTo(5207L);
        assertThat(proposal.changedConditions()).containsExactly("term_months");
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A6: 再起案の間に規則か同じ対象の稟議が変わった", businessRules = {"BR-003", "BR-009"},
            requirements = {"NFR-003"})
    void redrafts_a_rejected_request_only_once() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        approvals.redraft(redraft(subject, proposal, "一度めの再起案", defaultSteps()), DRAFTER);

        // 同じ否決からもう一度再起案する(別の画面から): 同じ対象の稟議が別の操作で起案された
        assertThatThrownBy(() -> approvals.redraft(redraft(subject, proposal, "二度めの再起案", defaultSteps()),
                ANOTHER_DRAFTER)).isInstanceOf(ApprovalConcurrentChangeException.class);
        assertThat(jdbc.queryForObject("select count(*) from workflow.approval_request where redrafted_from_id = ?",
                Integer.class, REJECTED)).isEqualTo(1);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-003"})
    void compares_with_a_redraft_rejected_again_even_when_its_id_is_smaller() {
        // 再起案した稟議の id は本体のシーケンスから振られ、テストデータの否決(5201)より小さい。
        // id の大きさではなく、最後に否決された稟議と比べる
        ApprovalSubject first = subject("deal:1", "48");
        long redrafted = approvals.redraft(redraft(first, approvals.proposeRedraft(first, DRAFTER), "一度めの再起案",
                defaultSteps()), DRAFTER).requestId();
        jdbc.update("update workflow.approval_request set status = 'REJECTED', decided_at = timestamp"
                + " '2026-12-01 10:00:00' where id = ?", redrafted);

        assertReason(() -> approvals.proposeRedraft(subject("deal:1", "48"), DRAFTER), Reason.SAME_CONDITIONS,
                redrafted);
        assertThat(approvals.proposeRedraft(subject("deal:1", "60"), DRAFTER).rejected().id()).isEqualTo(redrafted);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "Main Success Scenario", businessRules = {"BR-006", "BR-008"})
    void starts_in_approval_and_asks_only_the_first_approver_without_consultees() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);

        // UC-024 BR-003: 起案者は合議先を削れる
        SubmittedApproval submitted = approvals.redraft(redraft(subject, proposal, "直した稟議",
                List.of(main(1, MANAGER), main(2, DIRECTOR))), DRAFTER);

        assertThat(submitted.status()).isEqualTo(ApprovalStatus.IN_APPROVAL);
        assertThat(notices()).containsExactly(MANAGER + ":APPROVAL_REQUESTED");
    }

    /**
     * 新しい稟議を登録した後で、判断の依頼のお知らせを記録できずに失敗する(Failure Postconditions)。
     * 取り消しはテストのトランザクションの外でしか確かめられないので、このテストはトランザクションを持たない。
     */
    @Test
    @UseCase(id = "UC-029", scenario = "Failure Postconditions", businessRules = {"BR-010"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void registers_nothing_when_the_notice_cannot_be_recorded_after_the_request_was_registered() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        doThrow(new DataAccessResourceFailureException("お知らせを記録できない")).when(noticeRepository).insert(any());
        try {
            assertThatThrownBy(() -> approvals.redraft(redraft(subject, proposal, "直した稟議", defaultSteps()),
                    DRAFTER)).isInstanceOf(DataAccessResourceFailureException.class);

            // 稟議も、承認経路も、経路属性と条件も、再起案の元の結び付きも、お知らせも残らない
            assertThat(count()).isEqualTo(7);
            assertThat(jdbc.queryForObject("select count(*) from workflow.approval_request where redrafted_from_id = ?",
                    Integer.class, REJECTED)).isZero();
            assertThat(notices()).isEmpty();
        } finally {
            // 取り消されなかった場合でも、他のテストのためにテストデータを元に戻す
            String redrafts = "select id from workflow.approval_request where redrafted_from_id = " + REJECTED;
            jdbc.update("delete from workflow.approval_step where request_id in (" + redrafts + ")");
            jdbc.update("delete from workflow.approval_attribute where request_id in (" + redrafts + ")");
            jdbc.update("delete from workflow.approval_condition where request_id in (" + redrafts + ")");
            jdbc.update("delete from notification.notice where subject_ref in (select 'approval-request:' || id"
                    + " from workflow.approval_request where redrafted_from_id = " + REJECTED + ")");
            jdbc.update("delete from workflow.approval_request where redrafted_from_id = ?", REJECTED);
        }
    }

    // ---------------------------------------------------------------- A4、A5、A6、A8

    @Test
    @UseCase(id = "UC-029", scenario = "A4: 段の承認者が決まらない", businessRules = {"BR-006"})
    void leaves_a_step_without_default_user_empty_and_offers_candidates() {
        ProposedStep director = approvals.proposeRedraft(subject("deal:1", "48"), DRAFTER).route().steps().get(2);

        assertThat(director.userId()).isNull();
        assertThat(director.candidates()).extracting(Candidate::userId).containsExactly(DIRECTOR);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A5: 承認経路か件名が正しくない", businessRules = {"BR-006"})
    void rejects_an_empty_title_and_the_drafter_as_a_consultee_and_registers_nothing() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);

        InvalidApprovalDraftException e = catchThrowableOfType(InvalidApprovalDraftException.class,
                () -> approvals.redraft(redraft(subject, proposal, " ", List.of(consult(DRAFTER.userId()),
                        main(1, MANAGER), main(2, DIRECTOR))), DRAFTER));

        assertThat(e).isNotNull();
        assertThat(e.errors()).extracting(DraftError::field).containsExactlyInAnyOrder("title", "steps[0]");
        assertThat(count()).isEqualTo(7);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A6: 再起案の間に規則か同じ対象の稟議が変わった", requirements = {"NFR-003"})
    void registers_nothing_when_the_rule_changed_after_it_was_shown() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        jdbc.update("update workflow.route_rule set version = version + 1 where id = 5501");

        assertThatThrownBy(() -> approvals.redraft(redraft(subject, proposal, "直した稟議", defaultSteps()),
                DRAFTER)).isInstanceOf(ApprovalConcurrentChangeException.class);
        assertThat(count()).isEqualTo(7);
        assertThat(notices()).isEmpty();
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A6: 再起案の間に規則か同じ対象の稟議が変わった", businessRules = {"BR-009"},
            requirements = {"NFR-003"})
    void registers_nothing_when_another_request_for_the_subject_was_drafted_after_it_was_shown() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        // 別の操作で、同じ対象の新しい稟議が起案された
        jdbc.update("""
                insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, drafter_id,
                    route_rule_id, status, round, submitted_at)
                values (5299, 5001, 'UC029_TYPE', 'deal:1', '別の操作の稟議', 5102, 5501, 'IN_CONSULTATION', 1, now())""");

        assertThatThrownBy(() -> approvals.redraft(redraft(subject, proposal, "直した稟議", defaultSteps()),
                DRAFTER)).isInstanceOf(ApprovalConcurrentChangeException.class);
        assertThat(count()).isEqualTo(8);
        assertThat(notices()).isEmpty();
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A6: 再起案の間に規則か同じ対象の稟議が変わった", businessRules = {"BR-006"},
            requirements = {"NFR-003"})
    void shows_a_step_to_fix_when_its_user_became_inactive_after_the_route_was_shown() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        jdbc.update("update organization.app_user set active = false where id = ?", MANAGER);

        InvalidApprovalDraftException e = catchThrowableOfType(InvalidApprovalDraftException.class,
                () -> approvals.redraft(redraft(subject, proposal, "直した稟議", defaultSteps()), DRAFTER));

        // A6: 承認経路の利用者が無効になったら、A5 で直すべき段として示す
        assertThat(e).isNotNull();
        assertThat(e.errors()).extracting(DraftError::field).containsExactly("steps[1]");
        assertThat(count()).isEqualTo(7);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A6: 再起案の間に規則か同じ対象の稟議が変わった", businessRules = {"BR-006"},
            requirements = {"NFR-003"})
    void shows_a_step_to_fix_when_its_user_lost_the_position_after_the_route_was_shown() {
        ApprovalSubject subject = subject("deal:1", "48");
        RedraftProposal proposal = approvals.proposeRedraft(subject, DRAFTER);
        jdbc.update("update organization.app_user set position_id = 5601 where id = ?", MANAGER); // 課長 → 担当

        InvalidApprovalDraftException e = catchThrowableOfType(InvalidApprovalDraftException.class,
                () -> approvals.redraft(redraft(subject, proposal, "直した稟議", defaultSteps()), DRAFTER));

        assertThat(e).isNotNull();
        assertThat(e.errors()).extracting(DraftError::field).containsExactly("steps[1]");
        assertThat(count()).isEqualTo(7);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "A8: 申請の時点で稟議の条件が否決された稟議と同じになった",
            businessRules = {"BR-002", "BR-009"})
    void registers_nothing_when_the_conditions_went_back_to_the_rejected_ones() {
        RedraftProposal proposal = approvals.proposeRedraft(subject("deal:1", "48"), DRAFTER);

        // 案を受け取った後に業務の値が戻され、期間が否決された稟議と同じ 36 になった
        assertReason(() -> approvals.redraft(redraft(subject("deal:1", "36"), proposal, "直した稟議",
                defaultSteps()), DRAFTER), Reason.SAME_CONDITIONS, REJECTED);
        assertThat(count()).isEqualTo(7);
    }

    @Test
    @UseCase(id = "UC-029", scenario = "Preconditions")
    void lets_only_business_users_redraft() {
        ApprovalSubject subject = subject("deal:1", "48");

        assertThatThrownBy(() -> approvals.proposeRedraft(subject, ADMIN)).isInstanceOf(ApprovalForbiddenException.class);
        assertThatThrownBy(() -> approvals.redraft(new Redraft(subject, REJECTED, 5501, 0, "件名", null,
                defaultSteps()), ADMIN)).isInstanceOf(ApprovalForbiddenException.class);
        assertThat(count()).isEqualTo(7);
    }

    // ---------------------------------------------------------------- helpers

    private static ActingUser user(long id) {
        return new ActingUser(id, 5001, Set.of("BUSINESS_USER"));
    }

    /** 条件を変えた後の稟議の中身。通貨 JPY、期間は termMonths か月。 */
    private static ApprovalSubject subject(String subjectRef, String termMonths) {
        return new ApprovalSubject("UC029_TYPE", subjectRef, "業務の件名の案", Map.of("amount", AMOUNT),
                Map.of("currency", "JPY", "term_months", termMonths));
    }

    private static Redraft redraft(ApprovalSubject subject, RedraftProposal proposal, String title,
            List<StepAssignment> steps) {
        return new Redraft(subject, proposal.rejected().id(), proposal.route().routeRuleId(),
                proposal.route().routeRuleVersion(), title, "本文", steps);
    }

    private static List<StepAssignment> defaultSteps() {
        return List.of(consult(REVIEWER), main(1, MANAGER), main(2, DIRECTOR));
    }

    private static StepAssignment consult(Long userId) {
        return new StepAssignment(StepKind.CONSULTATION, null, userId);
    }

    private static StepAssignment main(int order, Long userId) {
        return new StepAssignment(StepKind.MAIN, order, userId);
    }

    private static void assertReason(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, Reason reason,
            Long existingRequestId) {
        ApprovalNotAllowedException e = catchThrowableOfType(ApprovalNotAllowedException.class, call);
        assertThat(e).as("UC-029 の拒否").isNotNull();
        assertThat(e.reason()).isEqualTo(reason);
        assertThat(e.existingRequestId()).isEqualTo(existingRequestId);
    }

    /** この利用組織(5001)の稟議の数。テストデータでは 7 件。 */
    private int count() {
        return jdbc.queryForObject("select count(*) from workflow.approval_request where organization_id = 5001",
                Integer.class);
    }

    /** この利用組織(5001)の利用者に届いたお知らせを「受け取る利用者:種類」で、届いた順に。 */
    private List<String> notices() {
        List<String> notices = new ArrayList<>();
        jdbc.query("select n.recipient_id, n.kind from notification.notice n join organization.app_user u"
                + " on u.id = n.recipient_id where u.organization_id = 5001 order by n.id",
                rs -> {
                    notices.add(rs.getLong(1) + ":" + rs.getString(2));
                });
        return notices;
    }
}
