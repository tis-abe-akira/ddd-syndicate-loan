package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.application.DrawdownExecutionService;
import com.example.syndicateloan.loan.application.DrawdownExecutionView;
import com.example.syndicateloan.organization.ActingUserProvider;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** UC-018 ドローダウンを実行する。 */
@RestController
@RequestMapping("/api/drawdowns/{drawdownId}")
public class DrawdownExecutionController {

    private final DrawdownExecutionService service;
    private final ActingUserProvider actingUser;

    public DrawdownExecutionController(DrawdownExecutionService service, ActingUserProvider actingUser) {
        this.service = service;
        this.actingUser = actingUser;
    }

    /** UC-018 step 1、2(と A1〜A5、A9、A10、実行済みなら step 8): 確定した拠出額とその合計、実行できない理由を示す。 */
    @GetMapping("/execution")
    public DrawdownExecutionView open(@PathVariable long drawdownId) {
        return service.open(drawdownId, actingUser.current());
    }

    /** UC-018 step 3〜8(と A1、A2、A4、A5、A7、A9、A10): 実行を確定し、ローンのシェアパイと返済予定表を示す。 */
    @PostMapping("/execution")
    public DrawdownExecutionView execute(@PathVariable long drawdownId, @RequestBody DrawdownExecutionRequest request) {
        return service.execute(drawdownId, request.version(), request.loanVersion(), actingUser.current());
    }

    /** UC-018 A3、A5、A6、A10(BR-010): ドローダウンを取り消す。 */
    @PostMapping("/cancellation")
    public DrawdownExecutionView cancel(
            @PathVariable long drawdownId, @RequestBody DrawdownCancellationRequest request) {
        return service.cancel(drawdownId, request.version(), actingUser.current());
    }

    /** UC-018 A1、A2(BR-011): 参加金融機関の拠出の依頼額を指定し直す。 */
    @PostMapping("/respecification")
    public DrawdownExecutionView respecify(
            @PathVariable long drawdownId, @Valid @RequestBody RespecificationRequest request) {
        Map<Long, BigDecimal> specified = new LinkedHashMap<>();
        for (RespecificationRequest.RequestedAmount contribution : request.contributions()) {
            if (specified.containsKey(contribution.organizationId())) {
                throw new IllegalArgumentException("duplicate organizationId: " + contribution.organizationId());
            }
            specified.put(contribution.organizationId(), contribution.requestedAmount());
        }
        return service.respecify(drawdownId, request.version(), specified, actingUser.current());
    }
}
