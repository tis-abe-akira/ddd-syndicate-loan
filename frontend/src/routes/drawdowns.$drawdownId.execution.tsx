import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute, notFound } from '@tanstack/react-router'
import { useState } from 'react'
import {
  api,
  type DrawdownCancellationRequest,
  type DrawdownExecutionRequest,
  type DrawdownExecutionView,
  type RespecificationRequest,
} from '../api/client'
import { drawdownExecutionQuery } from '../api/queries'
import { DrawdownExecution, type ExecutionOutcome } from '../components/DrawdownExecution'
import { ErrorBand } from '../components/ErrorBand'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'
import { formatDate } from '../lib/format'

export const Route = createFileRoute('/drawdowns/$drawdownId/execution')({
  params: {
    parse: ({ drawdownId }) => {
      if (!/^\d+$/.test(drawdownId)) throw notFound()
      return { drawdownId: Number(drawdownId) }
    },
    stringify: ({ drawdownId }) => ({ drawdownId: String(drawdownId) }),
  },
  component: DrawdownExecutionPage,
})

/**
 * UC-018 ドローダウンを実行する: reached from the drawdown requested on the facility (UC-016 A2) and from the notice
 * that the answers are complete (UC-017 BR-003). Each action answers with the drawdown as it now stands.
 */
function DrawdownExecutionPage() {
  const { drawdownId } = Route.useParams()
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const view = useQuery({ ...drawdownExecutionQuery(drawdownId, userId), enabled: userId !== undefined })
  const [outcome, setOutcome] = useState<ExecutionOutcome>()
  const settled = (done: ExecutionOutcome) => (next: DrawdownExecutionView) => {
    queryClient.setQueryData(drawdownExecutionQuery(drawdownId, userId).queryKey, next)
    void queryClient.invalidateQueries({ queryKey: ['drawdown-request', next.facilityId] })
    setOutcome(done)
  }
  const execute = useMutation({
    mutationFn: (body: DrawdownExecutionRequest) => api.executeDrawdown(drawdownId, body),
    onSuccess: settled('EXECUTED'),
  })
  const cancel = useMutation({
    mutationFn: (body: DrawdownCancellationRequest) => api.cancelDrawdown(drawdownId, body),
    onSuccess: settled('CANCELLED'),
  })
  const respecify = useMutation({
    mutationFn: (body: RespecificationRequest) => api.respecifyDrawdown(drawdownId, body),
    // BR-011: the amounts requested now change nothing, and the drawdown keeps its version.
    onSuccess: (next, body) => settled(next.version === body.version ? 'UNCHANGED' : 'RESPECIFIED')(next),
  })
  const actions = [execute, cancel, respecify]
  const start = () => {
    actions.forEach((action) => action.reset())
    setOutcome(undefined)
  }

  if (userId === undefined) return <SelectUserBand what="ドローダウンの実行" />
  if (view.isError) {
    return (
      <ErrorBand
        error={view.error}
        notFound="ドローダウンが見つかりません。自社がリード銀行でないファシリティのドローダウンは表示できません。"
      />
    )
  }
  if (!view.data) return <section className="band"><div className="container muted">読み込んでいます…</div></section>

  const drawdown = view.data
  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">ドローダウンの実行</h1>
          <p className="muted" style={{ margin: 0 }}>
            ドローダウン <span className="numeric">#{drawdown.drawdownId}</span> ・ ファシリティ{' '}
            <span className="numeric">#{drawdown.facilityId}</span> ・ 実行日 {formatDate(drawdown.drawdownDate)} ・ 通貨{' '}
            {drawdown.currency}
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          <DrawdownExecution
            // A new version of the drawdown (another action, or read again after A7) starts from step 2 again.
            key={`${userId}-${drawdown.version}-${drawdown.status}`}
            view={drawdown}
            busy={actions.some((action) => action.isPending)}
            error={actions.find((action) => action.error)?.error ?? null}
            outcome={outcome}
            onExecute={(body) => {
              start()
              execute.mutate(body)
            }}
            onCancel={(body) => {
              start()
              cancel.mutate(body)
            }}
            onRespecify={(body) => {
              start()
              respecify.mutate(body)
            }}
            onReload={() => {
              start()
              void view.refetch()
            }}
          />
        </div>
      </section>
    </>
  )
}
