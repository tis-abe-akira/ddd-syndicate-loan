package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.SharePie;
import java.util.Objects;

/**
 * ファシリティから借り手が資金を引き出す取引と、参加金融機関ごとの拠出の依頼額。
 *
 * @param id            記録する前は null
 * @param facilityId    引き出し元のファシリティ
 * @param terms         ドローダウンの条件
 * @param contributions 参加金融機関ごとの拠出の依頼額(0円を含む)
 * @param status        状態
 * @param version       楽観的排他制御のバージョン
 */
public record Drawdown(
        Long id, long facilityId, DrawdownTerms terms, SharePie contributions, DrawdownStatus status, int version) {

    public Drawdown {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(contributions, "contributions");
        Objects.requireNonNull(status, "status");
        // UC-016 BR-006 / NFR-001: the requested amounts add up to the amount to the yen.
        if (contributions.total().compareTo(terms.amount()) != 0) {
            throw new IllegalArgumentException("The contributions do not add up to the amount");
        }
    }

    /** UC-016 step 10: 依頼中のドローダウン(まだ記録していない)。 */
    public static Drawdown request(long facilityId, DrawdownTerms terms, SharePie contributions) {
        return new Drawdown(null, facilityId, terms, contributions, DrawdownStatus.REQUESTED, 0);
    }
}
