-- UC-029 否決された稟議を再起案する: サービスの層のテストのテストデータ。id は 5000 番台に固定する。

insert into organization.organization (id, name, kind, created_at)
values (5001, 'UC029 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (5002, 'UC029 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');

-- 職位: 担当(1) < 課長(2) < 部長(3)
insert into organization.position (id, organization_id, name, rank)
values (5601, 5001, '担当', 1),
       (5602, 5001, '課長', 2),
       (5603, 5001, '部長', 3),
       (5611, 5002, '課長', 2);

insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (5101, 5001, '起案 担当', 'drafter@uc029.example.com', 5601, true),
       (5102, 5001, '別の担当', 'drafter2@uc029.example.com', 5601, true),
       (5103, 5001, '課長', 'manager@uc029.example.com', 5602, true),
       (5104, 5001, '審査 合議', 'review@uc029.example.com', 5602, true),
       (5105, 5001, '組織管理者', 'admin@uc029.example.com', null, true),
       (5106, 5001, '部長', 'director@uc029.example.com', 5603, true),
       (5110, 5002, '他行 担当', 'other@uc029.example.com', 5611, true);
insert into organization.user_role (user_id, role)
values (5101, 'BUSINESS_USER'), (5102, 'BUSINESS_USER'), (5103, 'BUSINESS_USER'), (5104, 'BUSINESS_USER'),
       (5105, 'ORG_ADMIN'), (5106, 'BUSINESS_USER'), (5110, 'BUSINESS_USER');

-- UC029_TYPE: 合議(既定 5104)→ 課長(既定 5103)→ 部長(既定なし)
-- UC029_LIMITED: 1億円未満だけに合う規則
insert into workflow.route_rule (id, organization_id, subject_type, name, priority)
values (5501, 5001, 'UC029_TYPE', '金額があれば', 10),
       (5502, 5001, 'UC029_LIMITED', '1億円未満だけ', 10);
insert into workflow.route_rule_condition (id, route_rule_id, attribute_name, min_value, max_value)
values (5511, 5501, 'amount', 1, null),
       (5512, 5502, 'amount', null, 100000000);
insert into workflow.route_rule_step (id, route_rule_id, kind, step_order, position_id, default_user_id)
values (5521, 5501, 'CONSULTATION', null, null, 5104),
       (5522, 5501, 'MAIN', 1, 5602, 5103),
       (5523, 5501, 'MAIN', 2, 5603, null),
       (5531, 5502, 'MAIN', 1, 5602, 5103);

-- 5201: deal:1 の否決された稟議(条件は通貨 JPY・期間 36 か月)。否決は再起案の直前(2026-12-01 08:59)
-- 5202: 差し戻し、5203: 承認中、5204: 承認済、5205: 他行の否決
-- 5206 → 5207: deal:6 は否決(期間 36)の後、期間 48 に変えて再起案し、それもまた否決された
-- 5208: UC029_LIMITED の否決
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       route_rule_id, redrafted_from_id, status, round, submitted_at,
                                       decided_at, version)
values (5201, 5001, 'UC029_TYPE', 'deal:1', '否決された稟議', '前の本文', 5101, 5501, null, 'REJECTED', 1,
        timestamp '2026-11-30 10:00:00', timestamp '2026-12-01 08:59:00', 2),
       (5202, 5001, 'UC029_TYPE', 'deal:2', '差し戻された稟議', null, 5101, 5501, null, 'DRAFT', 1,
        timestamp '2026-11-30 10:00:00', null, 1),
       (5203, 5001, 'UC029_TYPE', 'deal:3', '承認中の稟議', null, 5101, 5501, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (5204, 5001, 'UC029_TYPE', 'deal:4', '承認済の稟議', null, 5101, 5501, null, 'APPROVED', 1,
        timestamp '2026-11-30 10:00:00', timestamp '2026-11-30 12:00:00', 1),
       (5205, 5002, 'UC029_TYPE', 'deal:5', '他行の否決', null, 5110, null, null, 'REJECTED', 1,
        timestamp '2026-11-30 10:00:00', timestamp '2026-11-30 12:00:00', 1),
       (5206, 5001, 'UC029_TYPE', 'deal:6', '最初に否決された稟議', null, 5101, 5501, null, 'REJECTED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-20 12:00:00', 1),
       (5207, 5001, 'UC029_TYPE', 'deal:6', '再起案もまた否決された稟議', null, 5101, 5501, 5206, 'REJECTED', 1,
        timestamp '2026-11-25 10:00:00', timestamp '2026-11-25 12:00:00', 1),
       (5208, 5001, 'UC029_LIMITED', 'deal:8', '規則の限られた否決', null, 5101, 5502, null, 'REJECTED', 1,
        timestamp '2026-11-30 10:00:00', timestamp '2026-11-30 12:00:00', 1);
insert into workflow.approval_attribute (request_id, name, value)
values (5201, 'amount', 50000000);
insert into workflow.approval_condition (request_id, name, value)
values (5201, 'currency', 'JPY'), (5201, 'term_months', '36'),
       (5206, 'currency', 'JPY'), (5206, 'term_months', '36'),
       (5207, 'currency', 'JPY'), (5207, 'term_months', '48'),
       (5208, 'currency', 'JPY'), (5208, 'term_months', '36');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at)
values (5301, 5201, 1, 'CONSULTATION', null, null, 5104, true, 'APPROVED', '異議なし',
        timestamp '2026-11-30 11:00:00'),
       (5302, 5201, 1, 'MAIN', 1, 5602, 5103, true, 'REJECTED', '条件が合わない', timestamp '2026-12-01 08:59:00'),
       (5303, 5201, 1, 'MAIN', 2, 5603, 5106, false, 'SKIPPED', null, null);
