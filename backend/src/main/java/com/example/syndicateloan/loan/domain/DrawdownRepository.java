package com.example.syndicateloan.loan.domain;

import java.util.List;
import java.util.Optional;

/** ドローダウンとその拠出のポート。 */
public interface DrawdownRepository {

    /** ファシリティの依頼中のドローダウン(UC-016 BR-007: 多くても一つ)。 */
    Optional<Drawdown> findRequestedByFacilityId(long facilityId);

    /**
     * ドローダウンと、参加金融機関ごとの拠出(未回答)を記録し、id を付けて返す。
     *
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 別の操作が、同じファシリティの依頼中の
     *                                                                   ドローダウンを先に記録したとき
     */
    Drawdown insert(Drawdown drawdown);

    /** UC-017 step 1: 参加金融機関に届いた、ドローダウンへの拠出の依頼。新しいドローダウンから。 */
    List<ContributionRequest> findContributionRequests(long organizationId);

    /** UC-017 step 2: ドローダウンへの、参加金融機関への拠出の依頼。ドローダウンがないか、依頼がなければ空。 */
    Optional<ContributionRequest> findContributionRequest(long drawdownId, long organizationId);

    /**
     * UC-017 step 5、BR-003: {@link #findContributionRequest} と同じ。トランザクションが終わるまで、ドローダウンの状態と
     * その拠出を、ほかの操作に変えさせない。
     */
    Optional<ContributionRequest> lockContributionRequest(long drawdownId, long organizationId);

    /** UC-017: 拠出の回答、確定した拠出額、回答の稟議を書き換える。依頼額と版は変えない。 */
    void updateContribution(DrawdownContribution contribution);
}
