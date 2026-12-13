package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.application.RecordedRepaymentView;
import com.example.syndicateloan.loan.application.RepaymentRecordingView;
import com.example.syndicateloan.loan.application.RepaymentService;
import com.example.syndicateloan.loan.domain.RepaymentInput;
import com.example.syndicateloan.organization.ActingUserProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** UC-019 返済の入金を記録する。ローンはファシリティごとに一つ(UC-018 BR-003)なので、ファシリティで指す。 */
@RestController
@RequestMapping("/api/facilities/{facilityId}/repayment")
public class RepaymentController {

    private final RepaymentService service;
    private final ActingUserProvider actingUser;

    public RepaymentController(RepaymentService service, ActingUserProvider actingUser) {
        this.service = service;
        this.actingUser = actingUser;
    }

    /** UC-019 step 1、2(と A1): 入金を記録する行と、今のローンのシェアパイを示す。 */
    @GetMapping
    public RepaymentRecordingView open(@PathVariable long facilityId) {
        return service.open(facilityId, actingUser.current());
    }

    /** UC-019 step 3〜9(と A2、A3、A4、A6、A7): 記録を確定し、各参加金融機関への配分と入金後のローンを示す。 */
    @PostMapping
    public RecordedRepaymentView record(@PathVariable long facilityId, @RequestBody RepaymentRequest request) {
        return service.record(facilityId, request.loanVersion(),
                new RepaymentInput(request.scheduleItemId(), request.receivedOn(), request.amount()),
                actingUser.current());
    }
}
