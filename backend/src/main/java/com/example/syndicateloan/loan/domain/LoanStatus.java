package com.example.syndicateloan.loan.domain;

/**
 * ローンの状態(エンティティモデル)。DRAFT はまだ引き出していない(初回のドローダウンの実行で ACTIVE になる、
 * UC-018 BR-003)、ACTIVE は返済中、OVERDUE は遅延、COMPLETED は完済済み。
 */
public enum LoanStatus {
    DRAFT, ACTIVE, OVERDUE, COMPLETED
}
