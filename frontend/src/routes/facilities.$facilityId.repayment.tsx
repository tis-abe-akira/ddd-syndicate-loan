import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute, notFound } from '@tanstack/react-router'
import { useState } from 'react'
import { api, type RecordedRepayment, type RepaymentRequest } from '../api/client'
import { repaymentRecordingQuery } from '../api/queries'
import { ErrorBand } from '../components/ErrorBand'
import { RepaymentRecording } from '../components/RepaymentRecording'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'
import { formatDate } from '../lib/format'

export const Route = createFileRoute('/facilities/$facilityId/repayment')({
  params: {
    parse: ({ facilityId }) => {
      if (!/^\d+$/.test(facilityId)) throw notFound()
      return { facilityId: Number(facilityId) }
    },
    stringify: ({ facilityId }) => ({ facilityId: String(facilityId) }),
  },
  component: RepaymentRecordingPage,
})

/**
 * UC-019 返済の入金を記録する: reached from the fixed facility of the deal (UC-015), next to requesting a drawdown.
 * Recording answers with the repayment and the loan as it now stands, so the next row can be recorded at once.
 */
function RepaymentRecordingPage() {
  const { facilityId } = Route.useParams()
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const view = useQuery({ ...repaymentRecordingQuery(facilityId, userId), enabled: userId !== undefined })
  const [recorded, setRecorded] = useState<RecordedRepayment>()
  const record = useMutation({
    mutationFn: (body: RepaymentRequest) => api.recordRepayment(facilityId, body),
    onSuccess: (next) => {
      queryClient.setQueryData(repaymentRecordingQuery(facilityId, userId).queryKey, next.recording)
      setRecorded(next.repayment)
    },
  })
  const start = () => {
    record.reset()
    setRecorded(undefined)
  }

  if (userId === undefined) return <SelectUserBand what="返済の入金の記録" />
  if (view.isError) {
    return (
      <ErrorBand
        error={view.error}
        notFound="ファシリティが見つかりません。自社がリード銀行でないファシリティのローンは表示できません。"
      />
    )
  }
  if (!view.data) return <section className="band"><div className="container muted">読み込んでいます…</div></section>

  const recording = view.data
  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">返済の入金の記録</h1>
          <p className="muted" style={{ margin: 0 }}>
            ファシリティ <span className="numeric">#{recording.facilityId}</span> ・ 融資案件{' '}
            <span className="numeric">#{recording.dealId}</span> ・ 通貨 {recording.currency} ・ 今日{' '}
            {formatDate(recording.today)}
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          <RepaymentRecording
            // A new version of the loan (a repayment recorded, or read again after A4) starts from step 2 again.
            key={`${userId}-${recording.loanVersion ?? 'none'}`}
            view={recording}
            recorded={recorded}
            busy={record.isPending}
            error={record.error}
            onRecord={(body) => {
              start()
              record.mutate(body)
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
