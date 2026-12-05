package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.loan.RateIndexUnavailableException;

/** 金利指標サービス(外部サービス、C-011)のポート。 */
public interface RateIndexClient {

    /**
     * UC-016 step 5: 基準金利を得る。A1 のとき(応えない、時間内に応えない、基準金利を返さない)例外を投げる。
     *
     * @throws RateIndexUnavailableException 基準金利を今は得られないとき(A1)
     */
    BaseRate baseRate();
}
