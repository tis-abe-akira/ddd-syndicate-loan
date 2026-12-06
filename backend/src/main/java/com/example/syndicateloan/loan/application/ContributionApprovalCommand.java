package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import java.math.BigDecimal;
import java.util.List;

/**
 * UC-017 step 5: 担当者が申請する回答の稟議。稟議の中身(種類・対象・経路属性・条件)は、サーバーが回答から組み立てる
 * (UC-024 BR-007)。
 *
 * @param drawdownId       ドローダウン
 * @param requestRevision  回答した依頼額の版(step 2 で示したもの、NFR-003)
 * @param answer           回答。空なら null
 * @param amount           拠出額。空なら null
 * @param routeRuleId      経路の案を出した規則
 * @param routeRuleVersion 規則のバージョン
 * @param title            件名
 * @param body             本文。なければ null
 * @param steps            起案者が直した承認経路
 */
public record ContributionApprovalCommand(
        long drawdownId,
        int requestRevision,
        String answer,
        BigDecimal amount,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        String body,
        List<StepAssignment> steps) {

    public ContributionApprovalCommand {
        steps = List.copyOf(steps);
    }
}
