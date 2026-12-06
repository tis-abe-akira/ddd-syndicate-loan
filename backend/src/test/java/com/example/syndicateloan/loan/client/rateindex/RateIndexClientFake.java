package com.example.syndicateloan.loan.client.rateindex;

import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.domain.BaseRate;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import java.math.BigDecimal;

/**
 * 金利指標サービスのポートの、メモリの中の偽物。サービスと API のテストが、本物のアダプタの代わりに使う
 * (テストが外部サービスにもモックのエンドポイントにも届かないように)。
 */
public class RateIndexClientFake implements RateIndexClient {

    /** 既定で返す基準金利。 */
    public static final BigDecimal DEFAULT_RATE = new BigDecimal("0.875");

    private BigDecimal rate = DEFAULT_RATE;
    private boolean unavailable;
    private int calls;

    /** 次から、この基準金利を返す。 */
    public void willReturn(BigDecimal rate) {
        this.rate = rate;
        this.unavailable = false;
    }

    /** 次から、基準金利を返さない(UC-016 A1)。 */
    public void willBeUnavailable() {
        this.unavailable = true;
    }

    /** 呼ばれた回数。 */
    public int calls() {
        return calls;
    }

    /** 既定の状態に戻す。 */
    public void reset() {
        rate = DEFAULT_RATE;
        unavailable = false;
        calls = 0;
    }

    @Override
    public BaseRate baseRate() {
        calls++;
        if (unavailable) {
            throw new RateIndexUnavailableException(null);
        }
        return new BaseRate(rate);
    }
}
