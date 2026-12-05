import { useQuery } from '@tanstack/react-query'
import { createFileRoute } from '@tanstack/react-router'
import { useState } from 'react'
import { ApiError, type ApprovalStatus } from '../api/client'
import { approvalRequestsQuery, assignedApprovalsQuery } from '../api/queries'
import { ApprovalList } from '../components/ApprovalList'
import { ErrorBand } from '../components/ErrorBand'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'

export const Route = createFileRoute('/approvals/')({ component: ApprovalsPage })

/** UC-025, UC-026 step 1 and UC-030 step 1, 2. */
function ApprovalsPage() {
  const userId = useActingUserId()
  const [status, setStatus] = useState<ApprovalStatus | undefined>(undefined)
  const assigned = useQuery({ ...assignedApprovalsQuery(userId), enabled: userId !== undefined })
  const requests = useQuery({ ...approvalRequestsQuery(status, userId), enabled: userId !== undefined })

  if (userId === undefined) return <SelectUserBand what="稟議" />
  // Only a business user decides (403 for the others, e.g. an organization admin who is a reportee).
  const notDeciding = assigned.error instanceof ApiError && assigned.error.status === 403
  const error = (notDeciding ? null : assigned.error) ?? requests.error
  if (error) return <ErrorBand error={error} />
  const assignedList = notDeciding ? [] : assigned.data

  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">稟議</h1>
          <p className="muted" style={{ margin: 0 }}>
            あなたが起案した稟議と、合議先・承認者・報告先として関わった、自社の稟議です。
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          {assignedList && requests.data ? (
            <ApprovalList assigned={assignedList} requests={requests.data} status={status} onStatusChange={setStatus} />
          ) : (
            <p className="muted">読み込んでいます…</p>
          )}
        </div>
      </section>
    </>
  )
}
