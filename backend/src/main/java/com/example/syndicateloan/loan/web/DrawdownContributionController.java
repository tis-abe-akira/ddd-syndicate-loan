package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.application.ContributionApprovalCommand;
import com.example.syndicateloan.loan.application.ContributionRequestSummary;
import com.example.syndicateloan.loan.application.ContributionRequestView;
import com.example.syndicateloan.loan.application.DrawdownContributionService;
import com.example.syndicateloan.organization.ActingUserProvider;
import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import com.example.syndicateloan.workflow.StepKind;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** UC-017 ドローダウンへの拠出を回答する(回答の稟議の起案、UC-024 を含む)。 */
@RestController
public class DrawdownContributionController {

    private final DrawdownContributionService service;
    private final ActingUserProvider actingUser;

    public DrawdownContributionController(DrawdownContributionService service, ActingUserProvider actingUser) {
        this.service = service;
        this.actingUser = actingUser;
    }

    /** UC-017 step 1(#92): 自社に届いている拠出の依頼の一覧。 */
    @GetMapping("/api/drawdown-contributions")
    public List<ContributionRequestSummary> list() {
        return service.list(actingUser.current());
    }

    /** UC-017 step 1、2(と A1): 自社への拠出の依頼を開く。 */
    @GetMapping("/api/drawdowns/{drawdownId}/contribution")
    public ContributionRequestView open(@PathVariable long drawdownId) {
        return service.open(drawdownId, actingUser.current());
    }

    /**
     * UC-017 step 3〜5(と A1〜A3、UC-024 step 1〜4): 回答を確かめ、回答の稟議の承認経路の案を受け取る。
     * 何も記録しない(A4)。
     */
    @PostMapping("/api/drawdowns/{drawdownId}/contribution/approval-proposal")
    public ContributionApprovalProposalResponse propose(
            @PathVariable long drawdownId, @RequestBody ContributionAnswerRequest request) {
        return ContributionApprovalProposalResponse.of(service.propose(drawdownId, request.requestRevision(),
                request.answer(), request.amount(), actingUser.current()));
    }

    /** UC-017 step 5、6(と A1〜A3): 回答の稟議を申請する。自社の回答は、稟議の承認を待つ未回答のまま。 */
    @PostMapping("/api/drawdowns/{drawdownId}/contribution/approval-request")
    @ResponseStatus(HttpStatus.CREATED)
    public ContributionApprovalResponse submit(
            @PathVariable long drawdownId, @Valid @RequestBody ContributionApprovalRequest request) {
        var steps = request.steps().stream()
                .map(s -> new StepAssignment(StepKind.valueOf(s.kind()), s.order(), s.userId()))
                .toList();
        return ContributionApprovalResponse.of(service.submit(new ContributionApprovalCommand(drawdownId,
                request.requestRevision(), request.answer(), request.amount(), request.routeRuleId(),
                request.routeRuleVersion(), request.title(), request.body(), steps), actingUser.current()));
    }
}
