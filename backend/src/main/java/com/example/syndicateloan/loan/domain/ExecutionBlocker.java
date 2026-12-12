package com.example.syndicateloan.loan.domain;

/**
 * UC-018 step 4: ドローダウンを今は実行できない理由。並びは確かめる順(先のものほど強い)。
 */
public enum ExecutionBlocker {
    /** ドローダウンはすでに実行済み。 */
    DRAWDOWN_EXECUTED,
    /** ドローダウンは取り消し済み。 */
    DRAWDOWN_CANCELLED,
    /** A5: 実行日を過ぎた。取り消すだけ(BR-010)。 */
    PAST_DRAWDOWN_DATE,
    /** A10: 依頼の後に祝日が登録され、実行日が銀行営業日でなくなった。取り消すだけ(BR-002)。 */
    DRAWDOWN_DATE_NOT_BUSINESS_DAY,
    /** A1: 拠出の回答が確定していない参加金融機関がいる。 */
    UNCONFIRMED_ANSWERS,
    /** A2、A3: 確定した拠出額の合計が、引き出す額と違う。依頼額を指定し直すか、取り消す。 */
    AMOUNT_MISMATCH,
    /** A9: 元利均等返済で、最終回より前に元本の残りがなくなるので、返済予定表を作れない(BR-005)。 */
    SCHEDULE_NOT_POSSIBLE,
    /** A4: 実行日より前。実行日の当日に実行できる。 */
    BEFORE_DRAWDOWN_DATE
}
