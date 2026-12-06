import { Link } from '@tanstack/react-router'
import type { ContributionApprovalProposal, ContributionApprovalRequest, ContributionApprovalResponse } from '../api/client'
import { draftedRoute } from '../lib/approvalDraft'
import { answerLabel } from '../lib/contribution'
import { formatYen } from '../lib/format'
import { ApprovalDraft } from './ApprovalDraft'

const STATUS: Record<string, string> = { IN_CONSULTATION: '合議中', IN_APPROVAL: '承認中' }

/**
 * UC-017 steps 5, 6 with UC-024 steps 4 to 10: the request for approval of the answer the backend has checked.
 * The answer and the amount go into the request as its conditions; stopping discards them (A4).
 */
export function ContributionApproval({
  proposal,
  submitting,
  error,
  submitted,
  onSubmit,
  onCancel,
  onDone,
}: {
  proposal: ContributionApprovalProposal
  submitting: boolean
  error: unknown
  submitted: ContributionApprovalResponse | undefined
  onSubmit: (request: ContributionApprovalRequest) => void
  onCancel: () => void
  onDone: () => void
}) {
  if (submitted) {
    // Step 6: the answer is in approval, and stays pending until the request is approved (BR-003).
    return (
      <div className="dark-card stack" role="status">
        <span className="caption-uppercase">回答の稟議を申請しました</span>
        <p className="display-sm" style={{ margin: 0 }}>
          稟議 #{submitted.requestId} は{STATUS[submitted.status] ?? submitted.status}です。
        </p>
        <p style={{ margin: 0 }}>自社の回答は、稟議の承認を待つ未回答のままです。承認されると確定します。</p>
        <div className="row">
          <Link to="/approvals/$requestId" params={{ requestId: submitted.requestId }} className="button button-secondary">
            稟議 #{submitted.requestId} を開く
          </Link>
          <button type="button" className="button button-secondary" onClick={onDone}>
            依頼に戻る
          </button>
        </div>
      </div>
    )
  }

  return (
    <ApprovalDraft
      heading="回答の稟議を起案する"
      note={
        <>
          回答 <strong>{answerLabel(proposal.answer)}</strong> ・ 拠出額{' '}
          <strong className="numeric">{formatYen(proposal.amount)}</strong> が、稟議にかかります。
        </>
      }
      proposal={proposal}
      submitting={submitting}
      error={error}
      onSubmit={(form) =>
        onSubmit({
          requestRevision: proposal.requestRevision,
          answer: proposal.answer,
          amount: proposal.amount,
          routeRuleId: proposal.routeRuleId,
          routeRuleVersion: proposal.routeRuleVersion,
          ...draftedRoute(form),
        })
      }
      onCancel={onCancel}
    />
  )
}
