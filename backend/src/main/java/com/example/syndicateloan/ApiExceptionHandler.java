package com.example.syndicateloan;

import com.example.syndicateloan.loan.ContributionRoomExceededException;
import com.example.syndicateloan.loan.DrawdownNotExecutableException;
import com.example.syndicateloan.loan.RepaymentNotRecordableException;
import com.example.syndicateloan.organization.UnauthenticatedException;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.ExternalSystemException;
import com.example.syndicateloan.shared.ForbiddenException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.notification.NoticeNotFoundException;
import com.example.syndicateloan.shared.NotFoundException;
import com.example.syndicateloan.workflow.ApprovalConcurrentChangeException;
import com.example.syndicateloan.workflow.ApprovalForbiddenException;
import com.example.syndicateloan.workflow.ApprovalNotAllowedException;
import com.example.syndicateloan.workflow.ApprovalNotFoundException;
import com.example.syndicateloan.workflow.DecisionNotAllowedException;
import com.example.syndicateloan.workflow.InvalidApprovalDraftException;
import com.example.syndicateloan.workflow.ReportNotConfirmableException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** 例外を RFC 9457 の Problem Details にする(stack.md の API contract)。 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(InvalidInputException.class)
    ProblemDetail invalidInput(InvalidInputException e) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "invalid-input", e.getMessage());
        problem.setProperty("errors", e.errors());
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail illegalArgument(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-request", e.getMessage());
    }

    @ExceptionHandler(UnauthenticatedException.class)
    ProblemDetail unauthenticated(UnauthenticatedException e) {
        return problem(HttpStatus.UNAUTHORIZED, "unauthenticated", e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail forbidden(ForbiddenException e) {
        return problem(HttpStatus.FORBIDDEN, "forbidden", e.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "not-found", e.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail businessRule(BusinessRuleException e) {
        return problem(HttpStatus.CONFLICT, "business-rule", e.getMessage());
    }

    @ExceptionHandler(ConcurrentChangeException.class)
    ProblemDetail concurrentChange(ConcurrentChangeException e) {
        return problem(HttpStatus.CONFLICT, "concurrent-change", e.getMessage());
    }

    /** 外部サービスが応えない(UC-016 A1)。外部サービスの返した文言は見せない。 */
    @ExceptionHandler(ExternalSystemException.class)
    ProblemDetail externalSystemUnavailable(ExternalSystemException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "external-system-unavailable", e.getMessage());
    }

    /** UC-016 A6: 拠出の余地を超える参加金融機関と、その超える額(excesses)を添える。 */
    @ExceptionHandler(ContributionRoomExceededException.class)
    ProblemDetail contributionRoomExceeded(ContributionRoomExceededException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "contribution-room-exceeded", e.getMessage());
        problem.setProperty("excesses", e.excesses());
        return problem;
    }

    /**
     * UC-018 A1・A2・A4・A5・A9・A10: 業務ルールの違反(business-rule)に、理由(reason)と、画面が示す値(回答が確定していない
     * 参加金融機関、合計と引き出す額の差、実行日)を添える。
     */
    @ExceptionHandler(DrawdownNotExecutableException.class)
    ProblemDetail drawdownNotExecutable(DrawdownNotExecutableException e) {
        ProblemDetail problem = businessRule(e);
        problem.setProperty("reason", e.reason());
        problem.setProperty("drawdownDate", e.drawdownDate());
        problem.setProperty("unconfirmedParticipants", e.unconfirmedParticipants());
        problem.setProperty("difference", e.difference());
        return problem;
    }

    /**
     * UC-019 A2・A6・BR-001・BR-002: 業務ルールの違反(business-rule)に、理由(reason)と、画面が示す行(選んだ行と、A6 の
     * 返済日の古い入金のない行)を添える。
     */
    @ExceptionHandler(RepaymentNotRecordableException.class)
    ProblemDetail repaymentNotRecordable(RepaymentNotRecordableException e) {
        ProblemDetail problem = businessRule(e);
        problem.setProperty("reason", e.reason());
        problem.setProperty("scheduleItem", e.scheduleItem());
        problem.setProperty("olderUnpaidItem", e.olderUnpaidItem());
        return problem;
    }

    /** UC-024 A1・A2・A3: 理由(reason)と、進んでいるか否決された稟議(existingRequestId)を添える。 */
    @ExceptionHandler(ApprovalNotAllowedException.class)
    ProblemDetail approvalNotAllowed(ApprovalNotAllowedException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "approval-not-allowed", e.getMessage());
        problem.setProperty("reason", e.reason().name());
        problem.setProperty("existingRequestId", e.existingRequestId());
        return problem;
    }

    /** UC-024 A5: 直すべき項目(title、steps、steps[添字])を、入力の誤りと同じ形で返す。 */
    @ExceptionHandler(InvalidApprovalDraftException.class)
    ProblemDetail invalidApprovalDraft(InvalidApprovalDraftException e) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "invalid-input", e.getMessage());
        problem.setProperty("errors", e.errors());
        return problem;
    }

    @ExceptionHandler(ApprovalConcurrentChangeException.class)
    ProblemDetail approvalConcurrentChange(ApprovalConcurrentChangeException e) {
        return problem(HttpStatus.CONFLICT, "concurrent-change", e.getMessage());
    }

    @ExceptionHandler(ApprovalForbiddenException.class)
    ProblemDetail approvalForbidden(ApprovalForbiddenException e) {
        return problem(HttpStatus.FORBIDDEN, "forbidden", e.getMessage());
    }

    /** UC-031 A3: 他の利用者宛てのお知らせは、存在するかどうかも分からない。 */
    @ExceptionHandler(NoticeNotFoundException.class)
    ProblemDetail noticeNotFound(NoticeNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "not-found", e.getMessage());
    }

    /** UC-025・UC-026 A1、UC-030 A2: 他社の稟議と関わっていない稟議は、存在するかどうかも分からない(NFR-007)。 */
    @ExceptionHandler(ApprovalNotFoundException.class)
    ProblemDetail approvalNotFound(ApprovalNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "not-found", e.getMessage());
    }

    /** UC-027 A2: 確認する報告がない。 */
    @ExceptionHandler(ReportNotConfirmableException.class)
    ProblemDetail reportNotConfirmable(ReportNotConfirmableException e) {
        return problem(HttpStatus.CONFLICT, "report-not-confirmable", e.getMessage());
    }

    /** UC-025・UC-026 A2: 今は判断できない理由(reason)を添える。 */
    @ExceptionHandler(DecisionNotAllowedException.class)
    ProblemDetail decisionNotAllowed(DecisionNotAllowedException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "decision-not-allowed", e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String type, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("/problems/" + type));
        return problem;
    }
}
