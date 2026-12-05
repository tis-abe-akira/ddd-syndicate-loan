-- UC-030 稟議を照会する: API テストのテストデータ。id は 3000 番台に固定する。
-- お知らせは入れない(他のテストがお知らせの全件を数えるため)。要るテストが自分で入れる。

insert into organization.organization (id, name, kind, created_at)
values (3001, 'UC030 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (3002, 'UC030 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (3009, 'UC030 運営 SPC', 'OPERATOR', timestamp '2026-01-05 09:00:00');
insert into organization.position (id, organization_id, name, rank)
values (3601, 3001, '課長', 2);
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (3101, 3001, '起案者', 'drafter@uc030.example.com', null, true),
       (3102, 3001, '合議先', 'consult@uc030.example.com', null, true),
       (3103, 3001, '承認者', 'approver@uc030.example.com', 3601, true),
       (3104, 3001, '報告先', 'report@uc030.example.com', null, true),
       (3105, 3001, '関わりのない担当', 'outsider@uc030.example.com', null, true),
       (3106, 3001, '前の回の承認者', 'former@uc030.example.com', 3601, true),
       (3107, 3001, '組織管理者', 'admin@uc030.example.com', null, true),
       (3110, 3002, '他行の担当', 'other@uc030.example.com', null, true),
       (3190, 3009, '運用管理者', 'ops@uc030.example.com', null, true);
insert into organization.user_role (user_id, role)
values (3101, 'BUSINESS_USER'), (3102, 'BUSINESS_USER'), (3103, 'BUSINESS_USER'), (3104, 'BUSINESS_USER'),
       (3105, 'BUSINESS_USER'), (3106, 'BUSINESS_USER'), (3107, 'ORG_ADMIN'), (3110, 'BUSINESS_USER'),
       (3190, 'OPERATIONS_ADMIN');

-- 3201: 承認済。3202: 回 1 で前の回の承認者が差し戻し、再申請で回 2 の承認中。
-- 3203: 否決(UC030_OTHER)。3204: 3203 の再起案で合議中(報告先 3104 は関わっていない)。
-- 3205: 差し戻されたまま。3206: 他行の稟議
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       redrafted_from_id, status, round, submitted_at, decided_at, version)
values (3201, 3001, 'UC030_TYPE', 'deal:1', '承認済の稟議', '本文', 3101, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 3),
       (3202, 3001, 'UC030_TYPE', 'deal:2', '再申請した稟議', null, 3101, null, 'IN_APPROVAL', 2,
        timestamp '2026-11-28 10:00:00', null, 2),
       (3203, 3001, 'UC030_OTHER', 'deal:3', '否決された稟議', null, 3101, null, 'REJECTED', 1,
        timestamp '2026-11-25 10:00:00', timestamp '2026-11-26 15:00:00', 1),
       (3204, 3001, 'UC030_OTHER', 'deal:3', '再起案の稟議', null, 3101, 3203, 'IN_CONSULTATION', 1,
        timestamp '2026-11-29 10:00:00', null, 0),
       (3205, 3001, 'UC030_TYPE', 'deal:5', '差し戻された稟議', null, 3101, null, 'DRAFT', 1,
        timestamp '2026-11-27 10:00:00', null, 1),
       (3206, 3002, 'UC030_TYPE', 'deal:6', '他行の稟議', null, 3110, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0);
insert into workflow.approval_attribute (request_id, name, value)
values (3201, 'amount', 120000000);
insert into workflow.approval_condition (request_id, name, value)
values (3201, 'currency', 'JPY');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at)
values (3301, 3201, 1, 'CONSULTATION', null, null, 3102, true, 'APPROVED', '異議なし', timestamp '2026-11-20 12:00:00'),
       (3302, 3201, 1, 'MAIN', 1, 3601, 3103, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00'),
       (3303, 3201, 1, 'REPORT', null, null, 3104, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00'),
       (3311, 3202, 1, 'MAIN', 1, 3601, 3106, true, 'SENT_BACK', '根拠を足してください',
        timestamp '2026-11-27 12:00:00'),
       (3312, 3202, 1, 'REPORT', null, null, 3104, true, 'PENDING', null, null),
       (3313, 3202, 2, 'MAIN', 1, 3601, 3103, false, 'PENDING', null, null),
       (3314, 3202, 2, 'REPORT', null, null, 3104, true, 'PENDING', null, null),
       (3321, 3203, 1, 'MAIN', 1, 3601, 3103, true, 'REJECTED', '見送り', timestamp '2026-11-26 15:00:00'),
       (3322, 3203, 1, 'REPORT', null, null, 3104, true, 'PENDING', null, null),
       (3331, 3204, 1, 'CONSULTATION', null, null, 3102, true, 'PENDING', null, null),
       (3332, 3204, 1, 'MAIN', 1, 3601, 3103, true, 'PENDING', null, null),
       (3341, 3205, 1, 'MAIN', 1, 3601, 3103, true, 'SENT_BACK', '直してください', timestamp '2026-11-28 12:00:00'),
       (3342, 3205, 1, 'REPORT', null, null, 3102, true, 'PENDING', null, null),
       (3351, 3206, 1, 'MAIN', 1, null, 3110, true, 'PENDING', null, null);
