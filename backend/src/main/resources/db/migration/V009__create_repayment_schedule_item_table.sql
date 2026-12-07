-- loan モジュールの表。ドローダウンの返済予定表の行(REPAYMENT_SCHEDULE_ITEM)。
CREATE SEQUENCE loan.repayment_schedule_item_seq START WITH 1 INCREMENT BY 1 CACHE 50;

CREATE TABLE loan.repayment_schedule_item
(
    id             BIGINT DEFAULT nextval('loan.repayment_schedule_item_seq') PRIMARY KEY,
    drawdown_id    BIGINT         NOT NULL,
    installment_no INTEGER        NOT NULL,
    due_date       DATE           NOT NULL,
    principal      NUMERIC(15, 0) NOT NULL,
    interest       NUMERIC(15, 0) NOT NULL,
    CONSTRAINT repayment_schedule_item_drawdown_id_fk FOREIGN KEY (drawdown_id) REFERENCES loan.drawdown (id),
    CONSTRAINT repayment_schedule_item_drawdown_id_installment_no_uk UNIQUE (drawdown_id, installment_no),
    CONSTRAINT repayment_schedule_item_installment_no_ck CHECK (installment_no BETWEEN 1 AND 600),
    CONSTRAINT repayment_schedule_item_principal_ck CHECK (principal BETWEEN 0 AND 999999999999999),
    CONSTRAINT repayment_schedule_item_interest_ck CHECK (interest BETWEEN 0 AND 999999999999999),
    -- UC-018 BR-007: A due date is not a weekend day and not Dec 31 - Jan 3 (holidays: service).
    CONSTRAINT repayment_schedule_item_due_date_ck CHECK (
        EXTRACT(ISODOW FROM due_date) BETWEEN 1 AND 5
            AND NOT (EXTRACT(MONTH FROM due_date) = 12 AND EXTRACT(DAY FROM due_date) = 31)
            AND NOT (EXTRACT(MONTH FROM due_date) = 1 AND EXTRACT(DAY FROM due_date) <= 3))
);
