import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute, notFound } from '@tanstack/react-router'
import { api, type DrawdownRequest as DrawdownRequestBody } from '../api/client'
import { drawdownRequestQuery } from '../api/queries'
import { DrawdownRequest } from '../components/DrawdownRequest'
import { ErrorBand } from '../components/ErrorBand'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'
import { formatDate } from '../lib/format'

export const Route = createFileRoute('/facilities/$facilityId/drawdown')({
  params: {
    parse: ({ facilityId }) => {
      if (!/^\d+$/.test(facilityId)) throw notFound()
      return { facilityId: Number(facilityId) }
    },
    stringify: ({ facilityId }) => ({ facilityId: String(facilityId) }),
  },
  component: DrawdownRequestPage,
})

/** UC-016 ドローダウンを依頼する. Leaving the page without confirming discards the input (A7). */
function DrawdownRequestPage() {
  const { facilityId } = Route.useParams()
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const view = useQuery({ ...drawdownRequestQuery(facilityId, userId), enabled: userId !== undefined })
  // Steps 4, 5 (A1): asked for on demand, and forgotten with the rest of the input when the user leaves.
  const baseRate = useMutation({ mutationFn: () => api.baseRate(facilityId) })
  const request = useMutation({
    mutationFn: (body: DrawdownRequestBody) => api.requestDrawdown(facilityId, body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['drawdown-request', facilityId] }),
  })

  if (userId === undefined) return <SelectUserBand what="ドローダウンの依頼" />
  if (view.isError) {
    return (
      <ErrorBand
        error={view.error}
        notFound="ファシリティが見つかりません。自社がリード銀行でないファシリティは表示できません。"
      />
    )
  }
  if (!view.data) return <section className="band"><div className="container muted">読み込んでいます…</div></section>

  const facility = view.data
  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">ドローダウンの依頼</h1>
          <p className="muted" style={{ margin: 0 }}>
            ファシリティ <span className="numeric">#{facility.facilityId}</span> ・ 通貨 {facility.currency} ・ 引き出せる期間{' '}
            {formatDate(facility.startDate)} 〜 {formatDate(facility.endDate)}
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          <DrawdownRequest
            key={userId}
            view={facility}
            baseRate={baseRate.data}
            baseRateError={baseRate.error}
            fetchingBaseRate={baseRate.isPending}
            submitting={request.isPending}
            error={request.error}
            requested={request.data}
            onBaseRate={() => baseRate.mutate()}
            onSubmit={(body) => request.mutate(body)}
            onReload={() => {
              request.reset()
              void view.refetch()
            }}
          />
        </div>
      </section>
    </>
  )
}
