import { useQuery } from '@tanstack/react-query'
import { createFileRoute } from '@tanstack/react-router'
import { contributionRequestsQuery } from '../api/queries'
import { ContributionRequestList } from '../components/ContributionRequestList'
import { ErrorBand } from '../components/ErrorBand'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'

export const Route = createFileRoute('/contributions')({ component: ContributionRequestsPage })

/** UC-017 step 1 (#92): where investors and the lead bank start answering a contribution request. */
function ContributionRequestsPage() {
  const userId = useActingUserId()
  const requests = useQuery({ ...contributionRequestsQuery(userId), enabled: userId !== undefined })

  if (userId === undefined) return <SelectUserBand what="拠出の依頼" />
  if (requests.isError) return <ErrorBand error={requests.error} />

  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">拠出の依頼</h1>
          <p className="muted" style={{ margin: 0 }}>
            自社に届いている、ドローダウンへの拠出の依頼です。開いて、応諾・辞退・増額を回答の稟議にかけます。
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          {requests.data ? <ContributionRequestList requests={requests.data} /> : <p className="muted">読み込んでいます…</p>}
        </div>
      </section>
    </>
  )
}
