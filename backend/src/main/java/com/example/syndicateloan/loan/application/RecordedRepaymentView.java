package com.example.syndicateloan.loan.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * UC-019 step 9: 記録した入金と各参加金融機関への元本と利息の配分、入金後のローン(シェアパイ、状態、続けて入金を記録する
 * 行)。
 *
 * @param repayment 記録した入金と配分
 * @param recording 入金後の、返済の入金の記録の画面に示す内容
 */
public record RecordedRepaymentView(RecordedRepayment repayment, RepaymentRecordingView recording) {

    /**
     * 記録した入金。
     *
     * @param repaymentId    入金
     * @param scheduleItemId 対応する返済予定表の行
     * @param drawdownId     行のドローダウン
     * @param installmentNo  何回目の返済か
     * @param dueDate        返済日
     * @param receivedOn     入金日
     * @param principal      元本の額
     * @param interest       利息の額
     * @param recordedBy     記録した担当者
     * @param recordedAt     記録した日時
     * @param distributions  参加金融機関ごとの元本と利息の配分
     */
    public record RecordedRepayment(long repaymentId, long scheduleItemId, long drawdownId, int installmentNo,
            LocalDate dueDate, LocalDate receivedOn, BigDecimal principal, BigDecimal interest, long recordedBy,
            LocalDateTime recordedAt, List<Distribution> distributions) {

        public RecordedRepayment {
            distributions = List.copyOf(distributions);
        }
    }

    /**
     * 一つの参加金融機関への配分。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param principal        元本の配分(ローンの持分から引いた額)
     * @param interest         利息の配分
     */
    public record Distribution(long organizationId, String organizationName, BigDecimal principal,
            BigDecimal interest) {
    }
}
