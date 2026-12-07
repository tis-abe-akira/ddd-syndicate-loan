-- UC-018 ドローダウンを実行する: API テストのテストデータ。
-- id は 18000 番台に固定し、本体のシーケンス(1 から)と、ほかのユースケースのテストデータとぶつからないようにする。
-- API テストは 18000〜18499、E2E は 18500〜18999 を使う。
-- お知らせは入れない(テストが、実行・取り消し・指定し直しで届いたお知らせだけを数えるため)。
-- API テストの業務の「今日」は 2026-12-03(木、日本時間)。

-- 利用組織: リード銀行、参加行 A・B、他行(参加していない)、借り手
insert into organization.organization (id, name, kind, created_at)
values (18001, 'UC018 リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (18002, 'UC018 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (18003, 'UC018 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (18004, 'UC018 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (18005, 'UC018 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

-- 回答の稟議の職位: 参加行 B の課長
insert into organization.position (id, organization_id, name, rank)
values (18151, 18003, '課長', 2);

-- 利用者: リード銀行の担当・課長・退職者・組織管理者(業務ユーザーではない)、参加行 A の担当、参加行 B の担当・課長、
-- 他行の担当、借り手の担当・退職者
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (18101, 18001, 'リード担当', 'lead.user@uc018.example.com', null, true),
       (18102, 18001, 'リード課長', 'lead.manager@uc018.example.com', null, true),
       (18103, 18001, 'リード退職者', 'lead.retired@uc018.example.com', null, false),
       (18104, 18001, 'リード管理者', 'lead.admin@uc018.example.com', null, true),
       (18111, 18002, '参加行A担当', 'a.user@uc018.example.com', null, true),
       (18121, 18003, '参加行B担当', 'b.user@uc018.example.com', null, true),
       (18122, 18003, '参加行B課長', 'b.manager@uc018.example.com', 18151, true),
       (18131, 18004, '他行担当', 'other.user@uc018.example.com', null, true),
       (18141, 18005, '借り手担当', 'borrower.user@uc018.example.com', null, true),
       (18142, 18005, '借り手退職者', 'borrower.retired@uc018.example.com', null, false);
insert into organization.user_role (user_id, role)
values (18101, 'BUSINESS_USER'),
       (18102, 'BUSINESS_USER'),
       (18103, 'BUSINESS_USER'),
       (18104, 'ORG_ADMIN'),
       (18111, 'BUSINESS_USER'),
       (18121, 'BUSINESS_USER'),
       (18122, 'BUSINESS_USER'),
       (18131, 'BUSINESS_USER'),
       (18141, 'BUSINESS_USER'),
       (18142, 'BUSINESS_USER');

-- 回答の稟議の承認経路の規則: 参加行 B
insert into workflow.route_rule (id, organization_id, subject_type, name, priority)
values (18161, 18003, 'DRAWDOWN_CONTRIBUTION', 'UC018 拠出の回答', 10);
insert into workflow.route_rule_condition (id, route_rule_id, attribute_name, min_value, max_value)
values (18163, 18161, 'amount', 0, null);
insert into workflow.route_rule_step (id, route_rule_id, kind, step_order, position_id, default_user_id)
values (18165, 18161, 'MAIN', 1, 18151, 18122);

-- 融資案件: リード銀行 18001、借り手 18005。ファシリティごとに一つ
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
select 18200 + n, 18005, 18001, 'UC018 融資案件 ' || n, 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 18101,
       timestamp '2026-02-01 10:00:00'
from generate_series(1, 16) as n;

-- ファシリティ(すべて FIXED、引き出せる期間 2026-11-02〜2027-03-31)
-- 18301 初回、18302 2回目、18306 未確定、18307 足りない: A 5千万 / B 3千万 / リード 2千万
-- ほか: A・B 1千万ずつ
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
select 18300 + n, 18200 + n, case when n in (1, 2, 6, 7) then 100000000 else 20000000 end, 'JPY',
       date '2026-11-02', date '2027-03-31', 'FIXED', null, 4
from generate_series(1, 16) as n;
insert into facility.facility_share (facility_id, organization_id, amount)
select 18300 + n, 18002, 50000000 from generate_series(1, 16) as n where n in (1, 2, 6, 7)
union all
select 18300 + n, 18003, 30000000 from generate_series(1, 16) as n where n in (1, 2, 6, 7)
union all
select 18300 + n, 18001, 20000000 from generate_series(1, 16) as n where n in (1, 2, 6, 7)
union all
select 18300 + n, 18002, 10000000 from generate_series(1, 16) as n where n not in (1, 2, 6, 7)
union all
select 18300 + n, 18003, 10000000 from generate_series(1, 16) as n where n not in (1, 2, 6, 7);

-- ローン
-- 18452(18302): 返済中。A 4,000万 / B 2,000万 / リード 1,000万
-- 18453(18303)、18454(18304): 返済中。A 800万 / B 500万(A の拠出の余地 200万)
-- 18455(18305): 完済済み。A・B 0円
-- 18457(18307): 返済中。A 4,500万 / B 2,000万 / リード 1,500万(拠出の余地 A 500万 / B 1,000万 / リード 500万)
-- 18462(18312): 返済中。A・B 100万ずつ
insert into loan.loan (id, facility_id, status, version)
values (18452, 18302, 'ACTIVE', 1),
       (18453, 18303, 'ACTIVE', 1),
       (18454, 18304, 'ACTIVE', 1),
       (18455, 18305, 'COMPLETED', 3),
       (18457, 18307, 'ACTIVE', 1),
       (18462, 18312, 'ACTIVE', 1);
insert into loan.loan_share (loan_id, organization_id, amount)
values (18452, 18002, 40000000),
       (18452, 18003, 20000000),
       (18452, 18001, 10000000),
       (18453, 18002, 8000000),
       (18453, 18003, 5000000),
       (18454, 18002, 8000000),
       (18454, 18003, 5000000),
       (18455, 18002, 0),
       (18455, 18003, 0),
       (18457, 18002, 45000000),
       (18457, 18003, 20000000),
       (18457, 18001, 15000000),
       (18462, 18002, 1000000),
       (18462, 18003, 1000000);

-- 休業日(C-005)。返済日の繰り下げを確かめる
insert into shared.holiday (holiday, name)
values (date '2027-05-03', '憲法記念日'),
       (date '2027-05-04', 'みどりの日'),
       (date '2027-05-05', 'こどもの日'),
       (date '2027-11-03', '文化の日');

-- ドローダウン(実行日は、特に書かなければ今日 2026-12-03)
-- 18401(18301): 初回。1,000万円、元利均等 12か月、年 1.2%。A 500万 / B 300万 / リード 200万で確定
-- 18402(18302): 2回目。600万円、バレット 3か月、年 1.5%。A 応諾 300万 / B 辞退 0円 / リード 増額 300万で確定
-- 18403(18303): 300万円。A 200万 / B 100万で確定。A のローンの持分がファシリティの持分ちょうどになる
-- 18404(18304): 300万円。A 2,000,001円 / B 999,999円で確定。A のローンの持分がファシリティの持分を 1円超える
-- 18405(18305): 完済済みのローンへの 200万円。A・B 100万ずつ確定
-- 18406(18306): 600万円。A 300万で確定、B 200万・リード 100万は未回答
-- 18407(18307): 1,000万円。A 応諾 400万 / B 辞退 0円(依頼 400万)/ リード 応諾 200万で確定。合計が 400万足りない
--        確定させた回答の稟議の id(18482〜18484)は、外部キーを張らないので稟議の行を入れない
-- 18408(18308): 600万円。A 増額 400万(依頼 300万)/ B 応諾 300万で確定。合計が 100万超える
-- 18409(18309): 200万円、実行日は明日 2026-12-04。A・B 100万ずつ確定
-- 18410(18310): 200万円、実行日は昨日 2026-12-02。A・B 100万ずつ確定
-- 18411(18311): 300万円。A 200万で確定、B 100万は回答の稟議 18481 が承認中(応諾 100万)
-- 18412(18312)、18413(18313)、18414(18314): 200万円。A・B 100万ずつ確定(トランザクションの外で動かすテスト用)
-- 18415(18315): 200万円。A 応諾 100万 / B 辞退 0円(依頼 100万)で確定(トランザクションの外で動かすテスト用)
-- 18416(18316): 200万円。A 辞退(依頼 100万、版 999)/ B 辞退(依頼 100万、版 998)で確定
-- 18417(18302): 実行済み。18418(18302): 取り消し済み
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (18401, 18301, 10000000, '設備資金', 1.200000, date '2026-12-03', 12, 'MONTHLY', 'EQUAL_INSTALLMENT', 'REQUESTED', null, 3),
       (18402, 18302, 6000000, '運転資金', 1.500000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 3),
       (18403, 18303, 3000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18404, 18304, 3000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18405, 18305, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18406, 18306, 6000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 1),
       (18407, 18307, 10000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 3),
       (18408, 18308, 6000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18409, 18309, 2000000, '運転資金', 1.000000, date '2026-12-04', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18410, 18310, 2000000, '運転資金', 1.000000, date '2026-12-02', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18411, 18311, 3000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 1),
       (18412, 18312, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18413, 18313, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18414, 18314, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18415, 18315, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18416, 18316, 2000000, '運転資金', 1.000000, date '2026-12-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 2),
       (18417, 18302, 10000000, '運転資金', 1.500000, date '2026-11-16', 60, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-11-16 10:00:00', 4),
       (18418, 18302, 5000000, '運転資金', 1.500000, date '2026-11-20', 12, 'MONTHLY', 'BULLET_PAYMENT', 'CANCELLED', null, 1);

-- 回答の稟議 18481: 参加行 B の、18411 への回答(応諾 100万円)。承認中
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       route_rule_id, redrafted_from_id, status, round, submitted_at, decided_at,
                                       version)
values (18481, 18003, 'DRAWDOWN_CONTRIBUTION', 'drawdown-contribution:18411:18003:1',
        'ドローダウン #18411(実行日 2026-12-03)への拠出の回答', null, 18121, 18161, null, 'IN_APPROVAL', 1,
        timestamp '2026-12-01 10:00:00', null, 1);
insert into workflow.approval_attribute (request_id, name, value)
values (18481, 'amount', 1000000);
insert into workflow.approval_condition (request_id, name, value)
values (18481, 'requested_amount', '1000000'),
       (18481, 'answer', 'ACCEPTED'),
       (18481, 'contribution_amount', '1000000');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at)
values (18491, 18481, 1, 'MAIN', 1, 18151, 18122, true, 'PENDING', null, null);

insert into loan.drawdown_contribution (drawdown_id, organization_id, requested_amount, answer, answered_amount,
                                        request_revision, approval_request_id)
values (18401, 18002, 5000000, 'ACCEPTED', 5000000, 1, null),
       (18401, 18003, 3000000, 'ACCEPTED', 3000000, 1, null),
       (18401, 18001, 2000000, 'ACCEPTED', 2000000, 1, null),
       (18402, 18002, 3000000, 'ACCEPTED', 3000000, 1, null),
       (18402, 18003, 1000000, 'DECLINED', 0, 1, null),
       (18402, 18001, 2000000, 'INCREASED', 3000000, 1, null),
       (18403, 18002, 2000000, 'ACCEPTED', 2000000, 1, null),
       (18403, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18404, 18002, 2000001, 'ACCEPTED', 2000001, 1, null),
       (18404, 18003, 999999, 'ACCEPTED', 999999, 1, null),
       (18405, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18405, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18406, 18002, 3000000, 'ACCEPTED', 3000000, 1, null),
       (18406, 18003, 2000000, 'PENDING', null, 1, null),
       (18406, 18001, 1000000, 'PENDING', null, 1, null),
       (18407, 18002, 4000000, 'ACCEPTED', 4000000, 1, 18482),
       (18407, 18003, 4000000, 'DECLINED', 0, 1, 18483),
       (18407, 18001, 2000000, 'ACCEPTED', 2000000, 1, 18484),
       (18408, 18002, 3000000, 'INCREASED', 4000000, 1, null),
       (18408, 18003, 3000000, 'ACCEPTED', 3000000, 1, null),
       (18409, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18409, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18410, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18410, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18411, 18002, 2000000, 'ACCEPTED', 2000000, 1, null),
       (18411, 18003, 1000000, 'PENDING', null, 1, 18481),
       (18412, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18412, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18413, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18413, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18414, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18414, 18003, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18415, 18002, 1000000, 'ACCEPTED', 1000000, 1, null),
       (18415, 18003, 1000000, 'DECLINED', 0, 1, null),
       (18416, 18002, 1000000, 'DECLINED', 0, 999, null),
       (18416, 18003, 1000000, 'DECLINED', 0, 998, null),
       (18417, 18002, 5000000, 'ACCEPTED', 5000000, 1, null),
       (18417, 18003, 3000000, 'ACCEPTED', 3000000, 1, null),
       (18417, 18001, 2000000, 'ACCEPTED', 2000000, 1, null),
       (18418, 18002, 2000000, 'PENDING', null, 1, null),
       (18418, 18003, 2000000, 'PENDING', null, 1, null),
       (18418, 18001, 1000000, 'PENDING', null, 1, null);
