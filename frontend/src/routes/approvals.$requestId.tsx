import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute, notFound } from '@tanstack/react-router'
import { api, type DecisionRequest } from '../api/client'
import { approvalHistoryQuery, approvalViewQuery, reportQuery } from '../api/queries'
import { ApprovalHistoryView } from '../components/ApprovalHistoryView'
import { DecisionPanel } from '../components/DecisionPanel'
import { ErrorBand } from '../components/ErrorBand'
import { ReportPanel } from '../components/ReportPanel'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'

export const Route = createFileRoute('/approvals/$requestId')({
  params: {
    parse: ({ requestId }) => {
      if (!/^\d+$/.test(requestId)) throw notFound()
      return { requestId: Number(requestId) }
    },
    stringify: ({ requestId }) => ({ requestId: String(requestId) }),
  },
  component: ApprovalPage,
})

/**
 * One approval request: its history (UC-030), the decision of a consultee or approver (UC-025, UC-026),
 * and the confirmation of a reportee (UC-027). The backend tells which of them this user may do.
 */
function ApprovalPage() {
  const { requestId } = Route.useParams()
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const enabled = userId !== undefined
  const history = useQuery({ ...approvalHistoryQuery(requestId, userId), enabled })
  const view = useQuery({ ...approvalViewQuery(requestId, userId), enabled })
  const report = useQuery({ ...reportQuery(requestId, userId), enabled })
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['approval-request', requestId] })
    void queryClient.invalidateQueries({ queryKey: ['approval-requests'] })
  }
  const decide = useMutation({
    mutationFn: (request: DecisionRequest) => api.decide(requestId, request),
    onSuccess: refresh,
  })
  const confirm = useMutation({ mutationFn: () => api.confirmReport(requestId), onSuccess: refresh })

  if (!enabled) return <SelectUserBand what="稟議" />
  if (history.isError) {
    return <ErrorBand error={history.error} notFound="稟議が見つかりません。関わっていない稟議と他社の稟議は表示できません。" />
  }
  if (!history.data) return <section className="band"><div className="container muted">読み込んでいます…</div></section>

  return (
    <>
      <section className="band">
        <div className="container stack">
          <span className="caption-uppercase">稟議 #{requestId}</span>
          <h1 className="display-md">{history.data.title}</h1>
        </div>
      </section>
      <section className="band">
        <div className="container stack">
          <ApprovalHistoryView history={history.data}>
            {view.data && (
              <DecisionPanel
                key={`${view.data.version}-${userId}`}
                view={view.data}
                submitting={decide.isPending}
                error={decide.error}
                decided={decide.data}
                onDecide={(request) => decide.mutate(request)}
                onReload={() => {
                  decide.reset()
                  refresh()
                }}
              />
            )}
            {report.data && (
              <ReportPanel
                report={report.data}
                confirming={confirm.isPending}
                error={confirm.error}
                confirmed={confirm.data}
                reportee={history.data.rounds.some((round) =>
                  round.steps.some((step) => step.kind === 'REPORT' && step.actorId === userId),
                )}
                onConfirm={() => confirm.mutate()}
              />
            )}
          </ApprovalHistoryView>
        </div>
      </section>
    </>
  )
}
