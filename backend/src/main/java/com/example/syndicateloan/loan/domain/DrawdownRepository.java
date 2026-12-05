package com.example.syndicateloan.loan.domain;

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
}
