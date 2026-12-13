package com.example.syndicateloan.loan.domain;

/**
 * UC-019 step 5: 選んだ行に入金を記録できない理由。並びは確かめる順(先のものほど強い)。
 */
public enum RepaymentBlocker {
    /** A7(BR-002): 行の入金は、すでに記録されている。 */
    ALREADY_PAID,
    /** A7(BR-001): 行の返済日が来ていない(返済日前の繰上返済は扱わない)。 */
    NOT_DUE,
    /** A6(BR-008): 同じドローダウンに、選んだ行より返済日の古い、入金のない行がある。 */
    OLDER_ITEM_UNPAID,
    /** A2(BR-001): 入金額が、行の元本と利息の合計に等しくない。一部入金と超過の入金は記録できない。 */
    AMOUNT_MISMATCH
}
