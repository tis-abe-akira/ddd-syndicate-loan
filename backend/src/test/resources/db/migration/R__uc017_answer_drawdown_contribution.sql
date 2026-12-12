-- UC-017 ドローダウンへの拠出を回答する: API テストのテストデータ。
-- id は 17000 番台に固定し、本体のシーケンス(1 から)と、ほかのユースケースのテストデータ(2000〜9000 番台)とぶつからないように
-- する。API テストは 17000〜17499、E2E は 17500〜17999 を使う。
-- お知らせは入れない(テストが、回答の確定で届いたお知らせだけを数えるため)。

-- 利用組織: リード銀行、参加行 A・B、他行(参加していない)、借り手
insert into organization.organization (id, name, kind, created_at)
values (17001, 'UC017 リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17002, 'UC017 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17003, 'UC017 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17004, 'UC017 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17005, 'UC017 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

-- 回答の稟議の職位: 参加行 A とリード銀行の課長
insert into organization.position (id, organization_id, name, rank)
values (17151, 17002, '課長', 2),
       (17152, 17001, '課長', 2);

-- 利用者: 参加行 A の担当・課長(回答の稟議の承認者)・組織管理者(業務ユーザーではない)・退職者、
-- リード銀行の担当・課長、参加行 B の担当、他行の担当
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (17101, 17001, 'リード担当', 'lead.user@uc017.example.com', null, true),
       (17102, 17001, 'リード課長', 'lead.manager@uc017.example.com', 17152, true),
       (17103, 17001, 'リード退職者', 'lead.retired@uc017.example.com', null, false),
       (17111, 17002, '参加行A担当', 'a.user@uc017.example.com', null, true),
       (17112, 17002, '参加行A課長', 'a.manager@uc017.example.com', 17151, true),
       (17113, 17002, '参加行A管理者', 'a.admin@uc017.example.com', null, true),
       (17121, 17003, '参加行B担当', 'b.user@uc017.example.com', null, true),
       (17131, 17004, '他行担当', 'other.user@uc017.example.com', null, true);
insert into organization.user_role (user_id, role)
values (17101, 'BUSINESS_USER'),
       (17102, 'BUSINESS_USER'),
       (17103, 'BUSINESS_USER'),
       (17111, 'BUSINESS_USER'),
       (17112, 'BUSINESS_USER'),
       (17113, 'ORG_ADMIN'),
       (17121, 'BUSINESS_USER'),
       (17131, 'BUSINESS_USER');

-- 回答の稟議の承認経路の規則: 参加行 A とリード銀行。拠出額が0円(辞退)でも当たるよう、下限は0円
insert into workflow.route_rule (id, organization_id, subject_type, name, priority)
values (17161, 17002, 'DRAWDOWN_CONTRIBUTION', 'UC017 拠出の回答', 10),
       (17162, 17001, 'DRAWDOWN_CONTRIBUTION', 'UC017 拠出の回答', 10);
insert into workflow.route_rule_condition (id, route_rule_id, attribute_name, min_value, max_value)
values (17163, 17161, 'amount', 0, null),
       (17164, 17162, 'amount', 0, null);
insert into workflow.route_rule_step (id, route_rule_id, kind, step_order, position_id, default_user_id)
values (17165, 17161, 'MAIN', 1, 17151, 17112),
       (17166, 17162, 'MAIN', 1, 17152, 17102);

-- 融資案件: リード銀行 17001、借り手 17005。ファシリティごとに一つ
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (17201, 17005, 17001, 'ローンのあるファシリティ', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17101, timestamp '2026-02-01 10:00:00'),
       (17202, 17005, 17001, '回答が確定した依頼', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17101, timestamp '2026-02-01 10:00:00'),
       (17203, 17005, 17001, '回答の稟議が進んでいる依頼', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17101, timestamp '2026-02-01 10:00:00');

-- ファシリティ(すべて FIXED)
-- 17301: A 5千万 / B 3千万 / リード 2千万。ローン A 4,200万 / B 2,000万 / リード 1,000万
--        拠出の余地(UC-016 BR-002)は A 800万 / B 1,000万 / リード 1,000万
-- 17302、17303: A・B 1千万ずつ、ローンなし
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (17301, 17201, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (17302, 17202, 20000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (17303, 17203, 20000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4);
insert into facility.facility_share (facility_id, organization_id, amount)
values (17301, 17002, 50000000),
       (17301, 17003, 30000000),
       (17301, 17001, 20000000),
       (17302, 17002, 10000000),
       (17302, 17003, 10000000),
       (17303, 17002, 10000000),
       (17303, 17003, 10000000);

insert into loan.loan (id, facility_id, status, version)
values (17451, 17301, 'ACTIVE', 1);
insert into loan.loan_share (loan_id, organization_id, amount)
values (17451, 17002, 42000000),
       (17451, 17003, 20000000),
       (17451, 17001, 10000000);

-- ドローダウン
-- 17401: 17301 の依頼中。1,500万円(A 600万 / B 400万 / リード 500万)、すべて未回答
-- 17402: 17301 の取消し済み(A は未回答のまま)
-- 17403: 17301 の実行済み(すべて応諾で確定)
-- 17404: 17302 の依頼中。A の回答は応諾で確定、B は未回答
-- 17405: 17303 の依頼中。A の回答の稟議 17481 が承認中、B は未回答
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (17401, 17301, 15000000, '設備資金', 1.250000, date '2026-12-15', 36, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17402, 17301, 5000000, '運転資金', 1.500000, date '2026-11-20', 12, 'MONTHLY', 'BULLET_PAYMENT', 'CANCELLED', null, 1),
       (17403, 17301, 10000000, '運転資金', 1.500000, date '2026-11-16', 60, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-11-16 10:00:00', 2),
       (17404, 17302, 4000000, '運転資金', 1.000000, date '2026-12-21', 12, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17405, 17303, 4000000, '運転資金', 1.000000, date '2026-12-21', 12, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0);

-- 回答の稟議 17481: 参加行 A の、17405 への回答(応諾 200万円)。承認中
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       route_rule_id, redrafted_from_id, status, round, submitted_at, decided_at,
                                       version)
values (17481, 17002, 'DRAWDOWN_CONTRIBUTION', 'drawdown-contribution:17405:17002:1',
        'ドローダウン #17405(実行日 2026-12-21)への拠出の回答', null, 17111, 17161, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 1);
insert into workflow.approval_attribute (request_id, name, value)
values (17481, 'amount', 2000000);
insert into workflow.approval_condition (request_id, name, value)
values (17481, 'requested_amount', '2000000'),
       (17481, 'answer', 'ACCEPTED'),
       (17481, 'contribution_amount', '2000000');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at)
values (17491, 17481, 1, 'MAIN', 1, 17151, 17112, true, 'PENDING', null, null);

insert into loan.drawdown_contribution (drawdown_id, organization_id, requested_amount, answer, answered_amount,
                                        request_revision, approval_request_id)
values (17401, 17002, 6000000, 'PENDING', null, 1, null),
       (17401, 17003, 4000000, 'PENDING', null, 1, null),
       (17401, 17001, 5000000, 'PENDING', null, 1, null),
       (17402, 17002, 2000000, 'PENDING', null, 1, null),
       (17402, 17003, 2000000, 'PENDING', null, 1, null),
       (17402, 17001, 1000000, 'PENDING', null, 1, null),
       (17403, 17002, 5000000, 'ACCEPTED', 5000000, 1, null),
       (17403, 17003, 3000000, 'ACCEPTED', 3000000, 1, null),
       (17403, 17001, 2000000, 'ACCEPTED', 2000000, 1, null),
       (17404, 17002, 2000000, 'ACCEPTED', 2000000, 1, null),
       (17404, 17003, 2000000, 'PENDING', null, 1, null),
       (17405, 17002, 2000000, 'PENDING', null, 1, 17481),
       (17405, 17003, 2000000, 'PENDING', null, 1, null);

-- ---------------------------------------------------------------------------------------------------------------
-- E2E(frontend/e2e/UC-017-ドローダウンへの拠出を回答する.spec.ts)のテストデータ。API テストは使わない。
-- E2E の業務の「今日」は 2026-12-03(TestSyndicateLoanApplication)で、実行日には遠い先の 2040 年の銀行営業日を使い、引き出せる期間を
-- 2040-12-28 までにする。テストごとに、融資案件・ファシリティ・ドローダウンを一つずつ持つ。実行日はテストごとに変え、
-- お知らせを実行日で見分ける。お知らせは入れない(UC-016 の API テストが、ドローダウンについてのお知らせを数えるため)。

insert into organization.organization (id, name, kind, created_at)
values (17501, 'UC017 E2E リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17502, 'UC017 E2E 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17503, 'UC017 E2E 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (17504, 'UC017 E2E 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

insert into organization.position (id, organization_id, name, rank)
values (17551, 17502, '課長', 2),
       (17552, 17501, '課長', 2);

insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (17601, 17501, 'E2E リード担当', 'lead.user@uc017-e2e.example.com', null, true),
       (17602, 17501, 'E2E リード課長', 'lead.manager@uc017-e2e.example.com', 17552, true),
       (17611, 17502, 'E2E 参加行A担当', 'a.user@uc017-e2e.example.com', null, true),
       (17612, 17502, 'E2E 参加行A課長', 'a.manager@uc017-e2e.example.com', 17551, true),
       (17621, 17503, 'E2E 参加行B担当', 'b.user@uc017-e2e.example.com', null, true);
insert into organization.user_role (user_id, role)
values (17601, 'BUSINESS_USER'),
       (17602, 'BUSINESS_USER'),
       (17611, 'BUSINESS_USER'),
       (17612, 'BUSINESS_USER'),
       (17621, 'BUSINESS_USER');

insert into workflow.route_rule (id, organization_id, subject_type, name, priority)
values (17561, 17502, 'DRAWDOWN_CONTRIBUTION', 'UC017 E2E 拠出の回答', 10),
       (17562, 17501, 'DRAWDOWN_CONTRIBUTION', 'UC017 E2E 拠出の回答', 10);
insert into workflow.route_rule_condition (id, route_rule_id, attribute_name, min_value, max_value)
values (17563, 17561, 'amount', 0, null),
       (17564, 17562, 'amount', 0, null);
insert into workflow.route_rule_step (id, route_rule_id, kind, step_order, position_id, default_user_id)
values (17565, 17561, 'MAIN', 1, 17551, 17612),
       (17566, 17562, 'MAIN', 1, 17552, 17602);

insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (17701, 17504, 17501, 'E2E 本シナリオ', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17702, 17504, 17501, 'E2E A2', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17703, 17504, 17501, 'E2E A3', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17704, 17504, 17501, 'E2E A4', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17705, 17504, 17501, 'E2E A1', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17706, 17504, 17501, 'E2E リード銀行の回答', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00'),
       (17707, 17504, 17501, 'E2E お知らせから', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 17601, timestamp '2026-02-01 10:00:00');

-- ファシリティ(すべて FIXED)
-- 17801 本シナリオ、17806 リード銀行の回答、17807 お知らせから: A 5千万 / B 3千万 / リード 2千万、ローンなし
-- 17802 A2: A・B 1千万ずつ、ローン A 800万(A の拠出の余地 200万)
-- 17803 A3、17804 A4、17805 A1: A・B 1千万ずつ、ローンなし
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (17801, 17701, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17802, 17702, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17803, 17703, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17804, 17704, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17805, 17705, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17806, 17706, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (17807, 17707, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4);
insert into facility.facility_share (facility_id, organization_id, amount)
values (17801, 17502, 50000000),
       (17801, 17503, 30000000),
       (17801, 17501, 20000000),
       (17802, 17502, 10000000),
       (17802, 17503, 10000000),
       (17803, 17502, 10000000),
       (17803, 17503, 10000000),
       (17804, 17502, 10000000),
       (17804, 17503, 10000000),
       (17805, 17502, 10000000),
       (17805, 17503, 10000000),
       (17806, 17502, 50000000),
       (17806, 17503, 30000000),
       (17806, 17501, 20000000),
       (17807, 17502, 50000000),
       (17807, 17503, 30000000),
       (17807, 17501, 20000000);

insert into loan.loan (id, facility_id, status, version)
values (17852, 17802, 'ACTIVE', 1);
insert into loan.loan_share (loan_id, organization_id, amount)
values (17852, 17502, 8000000),
       (17852, 17503, 2000000);

-- ドローダウン(17905 だけ取消し済み、ほかは依頼中)。17807 には、テストの中でリード銀行が依頼する
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (17901, 17801, 10000000, 'E2E 設備資金', 1.250000, date '2040-06-04', 36, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17902, 17802, 2000000, 'E2E 運転資金', 1.000000, date '2040-06-05', 12, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17903, 17803, 6000000, 'E2E 運転資金', 1.000000, date '2040-06-06', 12, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17904, 17804, 6000000, 'E2E 運転資金', 1.000000, date '2040-06-07', 12, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0),
       (17905, 17805, 6000000, 'E2E 運転資金', 1.000000, date '2040-06-08', 12, 'MONTHLY', 'BULLET_PAYMENT', 'CANCELLED', null, 1),
       (17906, 17806, 10000000, 'E2E 設備資金', 1.250000, date '2040-06-11', 36, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0);
insert into loan.drawdown_contribution (drawdown_id, organization_id, requested_amount, answer, answered_amount,
                                        request_revision, approval_request_id)
values (17901, 17502, 5000000, 'PENDING', null, 1, null),
       (17901, 17503, 3000000, 'PENDING', null, 1, null),
       (17901, 17501, 2000000, 'PENDING', null, 1, null),
       (17902, 17502, 1000000, 'PENDING', null, 1, null),
       (17902, 17503, 1000000, 'PENDING', null, 1, null),
       (17903, 17502, 3000000, 'PENDING', null, 1, null),
       (17903, 17503, 3000000, 'PENDING', null, 1, null),
       (17904, 17502, 3000000, 'PENDING', null, 1, null),
       (17904, 17503, 3000000, 'PENDING', null, 1, null),
       (17905, 17502, 3000000, 'PENDING', null, 1, null),
       (17905, 17503, 3000000, 'PENDING', null, 1, null),
       (17906, 17502, 5000000, 'PENDING', null, 1, null),
       (17906, 17503, 3000000, 'PENDING', null, 1, null),
       (17906, 17501, 2000000, 'PENDING', null, 1, null);
