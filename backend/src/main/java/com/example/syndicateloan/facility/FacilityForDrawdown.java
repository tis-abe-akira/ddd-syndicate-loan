package com.example.syndicateloan.facility;

import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * ドローダウン(UC-016)に要る、ファシリティの情報。
 *
 * @param id                 ファシリティ
 * @param dealId             組成元の融資案件
 * @param leadOrganizationId 融資案件のリード銀行
 * @param borrowerOrganizationId 融資案件の借り手(UC-018 step 7: 実行のお知らせを届ける)
 * @param currency           通貨
 * @param fixed              組成の稟議が承認され、FIXED になっている
 * @param startDate          引き出せる期間の初日
 * @param endDate            引き出せる期間の末日
 * @param sharePie           ファシリティのシェアパイ(参加金融機関ごとの持分)
 */
public record FacilityForDrawdown(
        long id,
        long dealId,
        long leadOrganizationId,
        long borrowerOrganizationId,
        String currency,
        boolean fixed,
        LocalDate startDate,
        LocalDate endDate,
        SharePie sharePie) {

    public FacilityForDrawdown {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(endDate, "endDate");
        Objects.requireNonNull(sharePie, "sharePie");
    }

    /** コミットメント額(シェアパイの合計)。 */
    public BigDecimal commitmentAmount() {
        return sharePie.total();
    }
}
