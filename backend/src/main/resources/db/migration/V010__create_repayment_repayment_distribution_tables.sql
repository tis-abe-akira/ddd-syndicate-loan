-- loan モジュールの表。借り手からの元本・利息の入金(REPAYMENT)と、参加金融機関ごとの配分(REPAYMENT_DISTRIBUTION)。
CREATE SEQUENCE loan.repayment_seq START WITH 1 INCREMENT BY 1 CACHE 50;

CREATE TABLE loan.repayment
(
    id               BIGINT DEFAULT nextval('loan.repayment_seq') PRIMARY KEY,
    loan_id          BIGINT         NOT NULL,
    schedule_item_id BIGINT         NOT NULL,
    received_on      DATE           NOT NULL,
    principal        NUMERIC(15, 0) NOT NULL,
    interest         NUMERIC(15, 0) NOT NULL,
    recorded_by      BIGINT         NOT NULL,
    recorded_at      TIMESTAMP      NOT NULL,
    CONSTRAINT repayment_loan_id_fk FOREIGN KEY (loan_id) REFERENCES loan.loan (id),
    CONSTRAINT repayment_schedule_item_id_fk
        FOREIGN KEY (schedule_item_id) REFERENCES loan.repayment_schedule_item (id),
    CONSTRAINT repayment_recorded_by_fk FOREIGN KEY (recorded_by) REFERENCES organization.app_user (id),
    -- UC-019 BR-002: A schedule row is paid once.
    CONSTRAINT repayment_schedule_item_id_uk UNIQUE (schedule_item_id),
    CONSTRAINT repayment_principal_ck CHECK (principal BETWEEN 0 AND 999999999999999),
    CONSTRAINT repayment_interest_ck CHECK (interest BETWEEN 0 AND 999999999999999),
    -- UC-019 BR-003: The day received is not after the day recorded.
    CONSTRAINT repayment_received_on_ck CHECK (received_on <= CAST(recorded_at AS DATE))
);

CREATE TABLE loan.repayment_distribution
(
    repayment_id    BIGINT         NOT NULL,
    organization_id BIGINT         NOT NULL,
    principal       NUMERIC(15, 0) NOT NULL,
    interest        NUMERIC(15, 0) NOT NULL,
    CONSTRAINT repayment_distribution_pk PRIMARY KEY (repayment_id, organization_id),
    CONSTRAINT repayment_distribution_repayment_id_fk FOREIGN KEY (repayment_id) REFERENCES loan.repayment (id),
    CONSTRAINT repayment_distribution_organization_id_fk
        FOREIGN KEY (organization_id) REFERENCES organization.organization (id),
    CONSTRAINT repayment_distribution_principal_ck CHECK (principal BETWEEN 0 AND 999999999999999),
    CONSTRAINT repayment_distribution_interest_ck CHECK (interest BETWEEN 0 AND 999999999999999)
);
