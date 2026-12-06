package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * UC-017 step 3: 担当者が決めた回答と拠出額。回答の稟議にかけ、承認されたら確定する(BR-003)。
 *
 * @param answer 回答(応諾、辞退、増額のいずれか)
 * @param amount 拠出額(円単位の整数、0円以上)
 */
public record ContributionReply(ContributionAnswer answer, BigDecimal amount) {

    public ContributionReply {
        Objects.requireNonNull(answer, "answer");
        Objects.requireNonNull(amount, "amount");
        if (answer == ContributionAnswer.PENDING) {
            throw new IllegalArgumentException("A reply is an answer, not PENDING");
        }
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Invalid amount: " + amount);
        }
        amount = amount.setScale(0);
    }
}
