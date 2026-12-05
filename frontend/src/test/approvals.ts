import type { ApprovalHistory, ApprovalStep, ApprovalView, NoticeList, ReportView } from '../api/client'

const consultee: ApprovalStep = {
  kind: 'CONSULTATION', order: null, positionName: null, actorId: 1108, actorName: '中村 由紀',
  decision: 'APPROVED', comment: '異議なし', decidedAt: '2026-11-30T10:00:00', confirmedAt: null,
}
const approver: ApprovalStep = {
  kind: 'MAIN', order: 1, positionName: '課長', actorId: 1104, actorName: '田中 誠',
  decision: 'PENDING', comment: null, decidedAt: null, confirmedAt: null,
}
const reportee: ApprovalStep = {
  kind: 'REPORT', order: null, positionName: null, actorId: 1102, actorName: '鈴木 一郎',
  decision: 'PENDING', comment: null, decidedAt: null, confirmedAt: null,
}

/** UC-025, UC-026 step 2: a formation request waiting for the first approver. */
export function approvalView(change: Partial<ApprovalView> = {}): ApprovalView {
  return {
    id: 7, title: '東都電機工業 ファシリティ組成', body: '組成の判断をお願いします。', status: 'IN_APPROVAL', round: 1,
    version: 3, drafterId: 1101, drafterName: '佐藤 花子', subjectType: 'FACILITY_FORMATION', subjectRef: 'facility:1301',
    attributes: { amount: 1200000000 }, conditions: {}, steps: [consultee, approver, reportee], blockedReason: null,
    ...change,
  }
}

/** UC-027 step 2: an approved request whose report the reportee has not confirmed yet. */
export function reportView(change: Partial<ReportView> = {}): ReportView {
  return {
    id: 7, title: '東都電機工業 ファシリティ組成', body: null, subjectType: 'FACILITY_FORMATION', subjectRef: 'facility:1301',
    drafterId: 1101, drafterName: '佐藤 花子', attributes: {}, conditions: {}, status: 'APPROVED',
    decidedAt: '2026-12-01T09:00:00', round: 1,
    steps: [consultee, { ...approver, decision: 'APPROVED', decidedAt: '2026-12-01T09:00:00' },
      { ...reportee, decision: 'NOTIFIED', decidedAt: '2026-12-01T09:00:00' }],
    confirmable: true, confirmedAt: null, ...change,
  }
}

/** UC-030 step 4: sent back in round 1, resubmitted and waiting in round 2. */
export function approvalHistory(change: Partial<ApprovalHistory> = {}): ApprovalHistory {
  return {
    id: 7, title: '東都電機工業 ファシリティ組成', body: null, subjectType: 'FACILITY_FORMATION', subjectRef: 'facility:1301',
    drafterId: 1101, drafterName: '佐藤 花子', attributes: { amount: 1200000000 }, conditions: {}, status: 'IN_APPROVAL',
    round: 2, submittedAt: '2026-11-30T09:00:00', decidedAt: null,
    rounds: [
      { round: 1, steps: [{ ...approver, decision: 'SENT_BACK', comment: '根拠を足してください', decidedAt: '2026-11-29T15:00:00' },
        { ...reportee, decision: 'NOT_REPORTED' }] },
      { round: 2, steps: [consultee, approver, reportee] },
    ],
    redraftedFromId: null, redraftedToId: null, ...change,
  }
}

/** UC-031 step 2: two unread notices and one read, newest first. */
export function noticeList(change: Partial<NoticeList> = {}): NoticeList {
  return {
    notices: [
      { id: 3, kind: 'APPROVAL_REQUESTED', message: '稟議「東都電機工業 ファシリティ組成」の承認の依頼が届きました。',
        subjectRef: 'approval-request:7', createdAt: '2026-12-01T08:30:00', readAt: null },
      { id: 2, kind: 'OTHER', message: 'お知らせです。', subjectRef: null, createdAt: '2026-11-30T10:00:00', readAt: null },
      { id: 1, kind: 'REPORTED', message: '稟議が承認されました。', subjectRef: 'approval-request:5',
        createdAt: '2026-11-28T10:00:00', readAt: '2026-11-29T10:00:00' },
    ],
    unreadCount: 2,
    listedAt: '2026-12-01T09:00:00',
    ...change,
  }
}
