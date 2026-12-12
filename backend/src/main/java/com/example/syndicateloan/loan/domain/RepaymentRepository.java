package com.example.syndicateloan.loan.domain;

/** 返済の入金と配分のポート。 */
public interface RepaymentRepository {

    /**
     * UC-019 step 2、5: ファシリティのローンの返済予定表(実行済みのドローダウンの行)と、それぞれの入金を記録したか。
     * 行がなければ空の予定表。
     */
    LoanRepaymentSchedule findSchedule(long facilityId);

    /**
     * UC-019 step 7: 入金と、参加金融機関ごとの配分を記録し、id を付けて返す。
     *
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 別の操作が、同じ行の入金を先に記録したとき(A4)
     */
    Repayment insert(Repayment repayment);
}
