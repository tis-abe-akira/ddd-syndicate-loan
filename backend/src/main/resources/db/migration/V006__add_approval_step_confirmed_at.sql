-- UC-027 稟議の報告を確認する: 報告先が報告を確認した日時。
ALTER TABLE workflow.approval_step
    ADD COLUMN confirmed_at TIMESTAMP;

-- UC-027 BR-001: only a reported (NOTIFIED) report step can be confirmed.
ALTER TABLE workflow.approval_step
    ADD CONSTRAINT approval_step_confirmed_at_ck
        CHECK (confirmed_at IS NULL OR (kind = 'REPORT' AND decision = 'NOTIFIED'));
