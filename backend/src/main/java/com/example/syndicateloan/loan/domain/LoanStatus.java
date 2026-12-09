package com.example.syndicateloan.loan.domain;

/**
 * ローンの状態(エンティティモデル)。DRAFT は初回のドローダウンで作ったまま入金がない、ACTIVE は返済中、
 * OVERDUE は遅延、COMPLETED は完済済み。
 */
public enum LoanStatus {
    DRAFT, ACTIVE, OVERDUE, COMPLETED
}
