package com.example.syndicateloan.loan.domain;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * UC-018 step 4: 実行できるか、依頼額を指定し直せるかを確かめるときの、ドローダウンの外の事実。
 *
 * @param today                     今日(日本時間)
 * @param drawdownDateIsBusinessDay 実行日が、今も銀行営業日か(BR-002、A10)
 * @param stalledAnswers            回答の稟議が否決されたか差し戻された、回答が確定していない参加金融機関(A1、BR-011)
 */
public record ExecutionCircumstances(LocalDate today, boolean drawdownDateIsBusinessDay, Set<Long> stalledAnswers) {

    public ExecutionCircumstances {
        Objects.requireNonNull(today, "today");
        stalledAnswers = Set.copyOf(stalledAnswers);
    }
}
