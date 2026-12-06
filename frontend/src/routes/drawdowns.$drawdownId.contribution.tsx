import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute, notFound } from '@tanstack/react-router'
import { api, type ContributionAnswerRequest, type ContributionApprovalRequest } from '../api/client'
import { contributionRequestQuery } from '../api/queries'
import { ContributionApproval } from '../components/ContributionApproval'
import { ContributionRequestDetail } from '../components/ContributionRequestDetail'
import { ErrorBand } from '../components/ErrorBand'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'
import { formatDate } from '../lib/format'

export const Route = createFileRoute('/drawdowns/$drawdownId/contribution')({
  params: {
    parse: ({ drawdownId }) => {
      if (!/^\d+$/.test(drawdownId)) throw notFound()
      return { drawdownId: Number(drawdownId) }
    },
    stringify: ({ drawdownId }) => ({ drawdownId: String(drawdownId) }),
  },
  component: ContributionRequestPage,
})

/**
 * UC-017 ドローダウンへの拠出を回答する: the request sent to the acting user's organization (steps 1, 2, A1),
 * the answer checked by the backend (steps 3, 4, A2, A3), and the request for approval (steps 5, 6).
 * Stopping before submitting discards the answer (A4).
 */
function ContributionRequestPage() {
  const { drawdownId } = Route.useParams()
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const view = useQuery({ ...contributionRequestQuery(drawdownId, userId), enabled: userId !== undefined })
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['contribution-request', drawdownId] }),
      queryClient.invalidateQueries({ queryKey: ['contribution-requests'] }),
    ])
  // Steps 3 to 5: the checked answer and the proposed route. Nothing is recorded (A4).
  const proposal = useMutation({
    mutationFn: (body: ContributionAnswerRequest) => api.proposeContributionApproval(drawdownId, body),
  })
  const approval = useMutation({
    mutationFn: (body: ContributionApprovalRequest) => api.submitContributionApproval(drawdownId, body),
    onSuccess: refresh,
  })
  const backToRequest = () => {
    proposal.reset()
    approval.reset()
  }

  if (userId === undefined) return <SelectUserBand what="拠出の依頼" />
  if (view.isError) {
    return (
      <ErrorBand
        error={view.error}
        notFound="拠出の依頼が見つかりません。自社が参加していないドローダウンは表示できません。"
      />
    )
  }
  if (!view.data) return <section className="band"><div className="container muted">読み込んでいます…</div></section>

  const request = view.data
  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">ドローダウンへの拠出の回答</h1>
          <p className="muted" style={{ margin: 0 }}>
            ドローダウン <span className="numeric">#{request.drawdownId}</span> ・ 実行日 {formatDate(request.drawdownDate)} ・
            自社 {request.organizationName}
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          {proposal.data ? (
            <ContributionApproval
              key={`${proposal.data.requestRevision}-${proposal.data.routeRuleVersion}`}
              proposal={proposal.data}
              submitting={approval.isPending}
              error={approval.error}
              submitted={approval.data}
              onSubmit={(body) => approval.mutate(body)}
              // A4: the answer typed is discarded; the organization's answer stays pending.
              onCancel={backToRequest}
              onDone={backToRequest}
            />
          ) : (
            <ContributionRequestDetail
              key={`${userId}-${request.requestRevision}-${request.blockedReason ?? 'open'}`}
              view={request}
              proposing={proposal.isPending}
              error={proposal.error}
              onPropose={(body) => proposal.mutate(body)}
              onReload={() => {
                proposal.reset()
                void view.refetch()
              }}
            />
          )}
        </div>
      </section>
    </>
  )
}
