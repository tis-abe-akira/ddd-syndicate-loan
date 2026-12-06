package com.example.syndicateloan.loan.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * UC-017 step 1、2: 一つの参加金融機関に届いた、ドローダウンへの拠出の依頼。ドローダウンの条件と状態、
 * その参加金融機関の拠出と回答。
 *
 * @param drawdownId     ドローダウン
 * @param facilityId     引き出し元のファシリティ
 * @param terms          ドローダウンの条件
 * @param drawdownStatus ドローダウンの状態
 * @param contribution   参加金融機関の拠出と回答
 */
public record ContributionRequest(
        long drawdownId,
        long facilityId,
        DrawdownTerms terms,
        DrawdownStatus drawdownStatus,
        DrawdownContribution contribution) {

    public ContributionRequest {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(drawdownStatus, "drawdownStatus");
        Objects.requireNonNull(contribution, "contribution");
    }

    /** 回答できない理由(UC-017 A1)。回答できるなら空。 */
    public Optional<BlockedReason> blockedReason() {
        // UC-017 A1: only a drawdown still requested is answered.
        if (drawdownStatus == DrawdownStatus.CANCELLED) {
            return Optional.of(BlockedReason.DRAWDOWN_CANCELLED);
        }
        if (drawdownStatus == DrawdownStatus.EXECUTED) {
            return Optional.of(BlockedReason.DRAWDOWN_EXECUTED);
        }
        // UC-017 BR-005: A confirmed answer is not changed.
        if (contribution.confirmed()) {
            return Optional.of(BlockedReason.ANSWER_CONFIRMED);
        }
        // UC-017 A1: one request on the answer to the current amount at a time (UC-024 BR-009).
        if (contribution.approvalRequestId() != null) {
            return Optional.of(BlockedReason.APPROVAL_IN_PROGRESS);
        }
        return Optional.empty();
    }

    /** UC-017 A1: 拠出の依頼に今は回答できない理由。 */
    public enum BlockedReason {
        /** ドローダウンが取り消された。 */
        DRAWDOWN_CANCELLED,
        /** ドローダウンが実行された。 */
        DRAWDOWN_EXECUTED,
        /** 自社の回答がすでに確定している。 */
        ANSWER_CONFIRMED,
        /** 今の依頼額への回答の稟議が、すでに進んでいる(差し戻されたものを含む)。 */
        APPROVAL_IN_PROGRESS
    }
}
