import type { FormationApprovalProposal, FormationApprovalRequest, FormationApprovalResponse } from '../api/client'
import { toApprovalRequest } from '../lib/approvalDraft'
import { ApprovalDraft } from './ApprovalDraft'

const STATUS: Record<string, string> = { IN_CONSULTATION: '合議中', IN_APPROVAL: '承認中' }

/**
 * UC-015 step 7, 8 with UC-024 steps 4 to 10: the drafter reviews the proposed route, picks a user for
 * every empty step, and submits. The request's content (amount, shares, period) is built by the backend.
 */
export function FormationApproval({
  proposal,
  submitting,
  error,
  submitted,
  onSubmit,
  onCancel,
}: {
  proposal: FormationApprovalProposal
  submitting: boolean
  error: unknown
  submitted: FormationApprovalResponse | undefined
  onSubmit: (request: FormationApprovalRequest) => void
  onCancel: () => void
}) {
  if (submitted) {
    return (
      <div className="dark-card stack" role="status">
        <span className="caption-uppercase">組成の稟議を申請しました</span>
        <p className="display-sm" style={{ margin: 0 }}>
          稟議 #{submitted.requestId} は{STATUS[submitted.status] ?? submitted.status}です。
        </p>
        <p style={{ margin: 0 }}>融資案件は組成中になり、稟議の間はファシリティを直せません。</p>
      </div>
    )
  }

  return (
    <ApprovalDraft
      heading="組成の稟議を起案する"
      note="コミットメント額、引き出せる期間、持分は、組成中のファシリティのまま稟議にかかります。"
      proposal={proposal}
      submitting={submitting}
      error={error}
      onSubmit={(form) => onSubmit(toApprovalRequest(proposal, form))}
      onCancel={onCancel}
    />
  )
}
