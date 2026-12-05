-- loan モジュールの表。ローンとそのシェアパイ(ADR-001)、ドローダウンと参加金融機関ごとの拠出。
CREATE SCHEMA IF NOT EXISTS loan;

CREATE SEQUENCE loan.loan_seq START WITH 1 INCREMENT BY 1 CACHE 50;

CREATE TABLE loan.loan
(
    id          BIGINT DEFAULT nextval('loan.loan_seq') PRIMARY KEY,
    facility_id BIGINT      NOT NULL,
    status      VARCHAR(20) NOT NULL,
    version     INTEGER     NOT NULL DEFAULT 0,
    CONSTRAINT loan_facility_id_fk FOREIGN KEY (facility_id) REFERENCES facility.facility (id),
    CONSTRAINT loan_facility_id_uk UNIQUE (facility_id),
    CONSTRAINT loan_status_ck CHECK (status IN ('DRAFT', 'ACTIVE', 'OVERDUE', 'COMPLETED'))
);

CREATE TABLE loan.loan_share
(
    loan_id         BIGINT         NOT NULL,
    organization_id BIGINT         NOT NULL,
    amount          NUMERIC(15, 0) NOT NULL,
    CONSTRAINT loan_share_pk PRIMARY KEY (loan_id, organization_id),
    CONSTRAINT loan_share_loan_id_fk FOREIGN KEY (loan_id) REFERENCES loan.loan (id),
    CONSTRAINT loan_share_organization_id_fk
        FOREIGN KEY (organization_id) REFERENCES organization.organization (id),
    CONSTRAINT loan_share_amount_ck CHECK (amount BETWEEN 0 AND 999999999999999)
);

CREATE SEQUENCE loan.drawdown_seq START WITH 1 INCREMENT BY 1 CACHE 50;

CREATE TABLE loan.drawdown
(
    id                   BIGINT DEFAULT nextval('loan.drawdown_seq') PRIMARY KEY,
    facility_id          BIGINT         NOT NULL,
    amount               NUMERIC(15, 0) NOT NULL,
    purpose              VARCHAR(500)   NOT NULL,
    annual_interest_rate NUMERIC(9, 6)  NOT NULL,
    drawdown_date        DATE           NOT NULL,
    term_months          INTEGER        NOT NULL,
    repayment_cycle      VARCHAR(20)    NOT NULL,
    repayment_method     VARCHAR(30)    NOT NULL,
    status               VARCHAR(20)    NOT NULL,
    executed_at          TIMESTAMP,
    version              INTEGER        NOT NULL DEFAULT 0,
    CONSTRAINT drawdown_facility_id_fk FOREIGN KEY (facility_id) REFERENCES facility.facility (id),
    -- UC-016 BR-003: The amount drawn is at least one yen.
    CONSTRAINT drawdown_amount_ck CHECK (amount BETWEEN 1 AND 999999999999999),
    -- UC-016 BR-008: The annual interest rate is between 0% and 100%.
    CONSTRAINT drawdown_annual_interest_rate_ck CHECK (annual_interest_rate BETWEEN 0 AND 100),
    -- UC-016 BR-008: The repayment term is between 1 and 600 months.
    CONSTRAINT drawdown_term_months_ck CHECK (term_months BETWEEN 1 AND 600),
    -- UC-016 BR-008: Repayment is monthly.
    CONSTRAINT drawdown_repayment_cycle_ck CHECK (repayment_cycle IN ('MONTHLY')),
    -- UC-016 BR-008: Equal installments or a bullet payment.
    CONSTRAINT drawdown_repayment_method_ck CHECK (repayment_method IN ('EQUAL_INSTALLMENT', 'BULLET_PAYMENT')),
    CONSTRAINT drawdown_status_ck CHECK (status IN ('REQUESTED', 'EXECUTED', 'CANCELLED')),
    CONSTRAINT drawdown_executed_at_ck CHECK (status <> 'EXECUTED' OR executed_at IS NOT NULL),
    -- UC-016 BR-004: The drawdown date is not a weekend day and not Dec 31 - Jan 3 (holidays: service).
    CONSTRAINT drawdown_drawdown_date_ck CHECK (
        EXTRACT(ISODOW FROM drawdown_date) BETWEEN 1 AND 5
            AND NOT (EXTRACT(MONTH FROM drawdown_date) = 12 AND EXTRACT(DAY FROM drawdown_date) = 31)
            AND NOT (EXTRACT(MONTH FROM drawdown_date) = 1 AND EXTRACT(DAY FROM drawdown_date) <= 3))
);

-- UC-016 BR-007: A facility has at most one requested drawdown at a time.
CREATE UNIQUE INDEX drawdown_facility_id_requested_uk ON loan.drawdown (facility_id) WHERE status = 'REQUESTED';

CREATE TABLE loan.drawdown_contribution
(
    drawdown_id         BIGINT         NOT NULL,
    organization_id     BIGINT         NOT NULL,
    requested_amount    NUMERIC(15, 0) NOT NULL,
    answer              VARCHAR(20)    NOT NULL,
    answered_amount     NUMERIC(15, 0),
    request_revision    INTEGER        NOT NULL,
    approval_request_id BIGINT,
    CONSTRAINT drawdown_contribution_pk PRIMARY KEY (drawdown_id, organization_id),
    CONSTRAINT drawdown_contribution_drawdown_id_fk FOREIGN KEY (drawdown_id) REFERENCES loan.drawdown (id),
    CONSTRAINT drawdown_contribution_organization_id_fk
        FOREIGN KEY (organization_id) REFERENCES organization.organization (id),
    CONSTRAINT drawdown_contribution_requested_amount_ck CHECK (requested_amount BETWEEN 0 AND 999999999999999),
    CONSTRAINT drawdown_contribution_answer_ck CHECK (answer IN ('PENDING', 'ACCEPTED', 'DECLINED', 'INCREASED')),
    CONSTRAINT drawdown_contribution_answered_amount_ck CHECK (answered_amount BETWEEN 0 AND 999999999999999),
    CONSTRAINT drawdown_contribution_request_revision_ck CHECK (request_revision BETWEEN 1 AND 999),
    CONSTRAINT drawdown_contribution_answer_amount_ck CHECK (
        answer = 'PENDING'
            OR (answer = 'ACCEPTED' AND answered_amount = requested_amount)
            OR (answer = 'DECLINED' AND answered_amount = 0)
            OR (answer = 'INCREASED' AND answered_amount > requested_amount))
);
