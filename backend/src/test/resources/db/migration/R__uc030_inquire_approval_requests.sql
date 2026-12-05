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

-- UC-030 の E2E テスト(frontend/e2e/UC-030-稟議を照会する.spec.ts)のテストデータ。
-- 照会は何も変えない(BR-006)ので、テストはどの順でも動く。お知らせは入れない(上と同じ)。
insert into organization.organization (id, name, kind, created_at)
values (3003, 'UC030 E2E 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (3004, 'UC030 E2E 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (3121, 3003, 'E2E 起案者', 'drafter@uc030-e2e.example.com', null, true),
       (3122, 3003, 'E2E 照会者', 'inquirer@uc030-e2e.example.com', null, true),
       (3123, 3003, 'E2E 決裁者', 'approver@uc030-e2e.example.com', null, true),
       (3124, 3003, 'E2E 未確認の報告先', 'unconfirmed.report@uc030-e2e.example.com', null, true),
       (3125, 3003, 'E2E 合議先', 'consult@uc030-e2e.example.com', null, true),
       (3126, 3003, 'E2E 再起案の起案者', 'redrafter@uc030-e2e.example.com', null, true),
       (3127, 3003, 'E2E 否決の報告先', 'rejected.report@uc030-e2e.example.com', null, true),
       (3128, 3003, 'E2E A1 関わっていない担当', 'a1.none@uc030-e2e.example.com', null, true),
       (3129, 3003, 'E2E A2 承認者', 'a2.approver@uc030-e2e.example.com', null, true),
       (3130, 3003, 'E2E A2 関わりのない担当', 'a2.outsider@uc030-e2e.example.com', null, true),
       (3131, 3004, 'E2E A2 他行の担当', 'a2.other@uc030-e2e.example.com', null, true);
insert into organization.user_role (user_id, role)
select id, 'BUSINESS_USER' from organization.app_user where id between 3121 and 3131;

-- 照会者 3122 が関わる稟議。申請(再申請)の新しい順に 3224、3222、3221、3223。
-- 3221: 起案者として。3222: 合議先として。3223: 回 1 で差し戻され(報告先として報告されず)、回 2 で承認済
-- (報告先として確認済み、もう一人の報告先は未確認)。3224: 回 1 の承認者としてだけ(差し戻した)。
-- 3225: 否決(報告先 3127 は報告されず)。3226: 3225 の再起案(3127 は関わっていない)。
-- 3227: A2。関わりのない担当と他行の担当には見えない
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       redrafted_from_id, status, round, submitted_at, decided_at, version)
values (3221, 3003, 'UC030_E2E', 'e2e:3221', 'E2E 起案した稟議', null, 3122, null, 'IN_CONSULTATION', 1,
        timestamp '2026-11-10 10:00:00', null, 0),
       (3222, 3003, 'UC030_E2E', 'e2e:3222', 'E2E 合議した稟議', null, 3121, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-12 10:00:00', null, 1),
       (3223, 3003, 'UC030_E2E', 'e2e:3223', 'E2E 再申請して承認された稟議', '経緯を確かめる稟議の本文です。', 3121,
        null, 'APPROVED', 2, timestamp '2026-11-07 10:00:00', timestamp '2026-11-08 15:00:00', 4),
       (3224, 3003, 'UC030_E2E', 'e2e:3224', 'E2E 前の回だけ承認した稟議', null, 3121, null, 'IN_APPROVAL', 2,
        timestamp '2026-11-14 10:00:00', null, 2),
       (3225, 3003, 'UC030_E2E', 'e2e:3225', 'E2E 否決された稟議', null, 3126, null, 'REJECTED', 1,
        timestamp '2026-11-16 10:00:00', timestamp '2026-11-17 15:00:00', 1),
       (3226, 3003, 'UC030_E2E', 'e2e:3225', 'E2E 再起案の稟議', null, 3126, 3225, 'IN_CONSULTATION', 1,
        timestamp '2026-11-18 10:00:00', null, 0),
       (3227, 3003, 'UC030_E2E', 'e2e:3227', 'E2E 関わった人だけに見える稟議', null, 3121, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-19 10:00:00', null, 0);
insert into workflow.approval_attribute (request_id, name, value)
values (3223, 'amount', 120000000);
insert into workflow.approval_condition (request_id, name, value)
values (3223, 'currency', 'JPY');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at, confirmed_at)
values (3361, 3221, 1, 'CONSULTATION', null, null, 3125, true, 'PENDING', null, null, null),
       (3362, 3221, 1, 'MAIN', 1, null, 3123, true, 'PENDING', null, null, null),
       (3363, 3222, 1, 'CONSULTATION', null, null, 3122, true, 'APPROVED', '異議なし',
        timestamp '2026-11-12 15:00:00', null),
       (3364, 3222, 1, 'MAIN', 1, null, 3123, true, 'PENDING', null, null, null),
       (3365, 3223, 1, 'MAIN', 1, null, 3123, true, 'SENT_BACK', '根拠を足してください',
        timestamp '2026-11-05 12:00:00', null),
       (3366, 3223, 1, 'REPORT', null, null, 3122, true, 'PENDING', null, null, null),
       (3367, 3223, 2, 'MAIN', 1, null, 3123, true, 'APPROVED', '承認します', timestamp '2026-11-08 15:00:00', null),
       (3368, 3223, 2, 'REPORT', null, null, 3122, true, 'NOTIFIED', null, timestamp '2026-11-08 15:00:00',
        timestamp '2026-11-09 09:30:00'),
       (3369, 3223, 2, 'REPORT', null, null, 3124, true, 'NOTIFIED', null, timestamp '2026-11-08 15:00:00', null),
       (3370, 3224, 1, 'MAIN', 1, null, 3122, true, 'SENT_BACK', '直してください', timestamp '2026-11-13 12:00:00',
        null),
       (3371, 3224, 2, 'MAIN', 1, null, 3123, true, 'PENDING', null, null, null),
       (3372, 3225, 1, 'MAIN', 1, null, 3123, true, 'REJECTED', '見送り', timestamp '2026-11-17 15:00:00', null),
       (3373, 3225, 1, 'REPORT', null, null, 3127, true, 'PENDING', null, null, null),
       (3374, 3226, 1, 'CONSULTATION', null, null, 3125, true, 'PENDING', null, null, null),
       (3375, 3226, 1, 'MAIN', 1, null, 3123, true, 'PENDING', null, null, null),
       (3376, 3227, 1, 'MAIN', 1, null, 3129, true, 'PENDING', null, null, null);
