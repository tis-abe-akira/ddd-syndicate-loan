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
    /** A1: 拠出の回答が確定していない参加金融機関がいる。 */
    UNCONFIRMED_ANSWERS,
    /** A2、A3: 確定した拠出額の合計が、引き出す額と違う。依頼額を指定し直すか、取り消す。 */
    AMOUNT_MISMATCH,
    /** A4: 実行日より前。実行日の当日に実行できる。 */
    BEFORE_DRAWDOWN_DATE
}
