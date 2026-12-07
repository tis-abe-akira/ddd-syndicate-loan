package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/**
 * UC-018 A2 step 2: 参加金融機関の拠出の依頼額の指定し直し。業務ルール(BR-011、円単位の整数を含む)の検証は
 * サービスがまとめて行い、ここでは形だけを確かめる。
 *
 * @param version       step 2 で受け取ったドローダウンのバージョン
 * @param contributions 参加金融機関ごとの、指定し直した後の依頼額(すべての参加金融機関)
 */
public record RespecificationRequest(int version, @NotNull @Valid List<RequestedAmount> contributions) {

    /**
     * 一つの参加金融機関の依頼額。今と同じ額なら、その参加金融機関の依頼額は変えない。
     *
     * @param organizationId  参加金融機関
     * @param requestedAmount 指定し直した後の依頼額
     */
    public record RequestedAmount(
            @NotNull Long organizationId,
            @Schema(types = {"number", "null"}) BigDecimal requestedAmount) {
    }
}
