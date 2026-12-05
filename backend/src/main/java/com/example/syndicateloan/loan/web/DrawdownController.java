package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.application.DrawdownRequestView;
import com.example.syndicateloan.loan.application.DrawdownService;
import com.example.syndicateloan.loan.domain.Drawdown;
import com.example.syndicateloan.loan.domain.DrawdownInput;
import com.example.syndicateloan.organization.ActingUserProvider;
import com.example.syndicateloan.organization.Organizations;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** UC-016 ドローダウンを依頼する。 */
@RestController
@RequestMapping("/api/facilities/{facilityId}")
public class DrawdownController {

    private final DrawdownService service;
    private final ActingUserProvider actingUser;
    private final Organizations organizations;

    public DrawdownController(DrawdownService service, ActingUserProvider actingUser, Organizations organizations) {
        this.service = service;
        this.actingUser = actingUser;
        this.organizations = organizations;
    }

    /** UC-016 step 1、2(と A2): 依頼を始め、利用可能額と各参加金融機関の拠出の余地を示す。 */
    @GetMapping("/drawdown-request")
    public DrawdownRequestView start(@PathVariable long facilityId) {
        return service.start(facilityId, actingUser.current());
    }

    /** UC-016 step 4、5(と A1): 基準金利を得る。得られなければ 503(A1)で、依頼は続けられる(BR-009)。 */
    @GetMapping("/base-rate")
    public BaseRateResponse baseRate(@PathVariable long facilityId) {
        return new BaseRateResponse(service.baseRate(facilityId, actingUser.current()).rate());
    }

    /** UC-016 step 7〜11(と A2〜A6): 依頼を確定し、ドローダウンを依頼中として記録する。 */
    @PostMapping("/drawdowns")
    @ResponseStatus(HttpStatus.CREATED)
    public DrawdownResponse request(@PathVariable long facilityId, @Valid @RequestBody DrawdownRequest request) {
        Map<Long, BigDecimal> contributions = null;
        if (request.contributions() != null) {
            contributions = new LinkedHashMap<>();
            for (DrawdownRequest.ContributionRequest contribution : request.contributions()) {
                if (contributions.containsKey(contribution.organizationId())) {
                    throw new IllegalArgumentException("duplicate organizationId: " + contribution.organizationId());
                }
                contributions.put(contribution.organizationId(), contribution.amount());
            }
        }
        DrawdownInput input = new DrawdownInput(request.amount(), request.purpose(), request.drawdownDate(),
                request.termMonths(), request.repaymentMethod(), request.annualInterestRate(), contributions);
        Drawdown drawdown = service.request(facilityId, input, actingUser.current());
        return DrawdownResponse.of(drawdown, organizations.namesOf(drawdown.contributions().shares().keySet()));
    }
}
