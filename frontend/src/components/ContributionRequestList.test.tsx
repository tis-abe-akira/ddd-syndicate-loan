import { screen, within } from '@testing-library/react'
import { contributionRequests } from '../test/contribution'
import { renderWithRouter } from '../test/router'
import { ContributionRequestList } from './ContributionRequestList'

describe('ContributionRequestList', () => {
  it('lists the requests sent to the organization, each opening its request (UC-017 step 1, #92)', async () => {
    await renderWithRouter(<ContributionRequestList requests={contributionRequests()} />)
    const open = within(screen.getByRole('row', { name: /#1402/ }))
    expect(open.getByRole('link', { name: 'ドローダウン #1402' })).toHaveAttribute('href', '/drawdowns/1402/contribution')
    expect(open.getByText('2026年12月15日')).toBeInTheDocument()
    expect(open.getByText('6,000,000 円')).toBeInTheDocument()
    expect(open.getByText('未回答')).toBeInTheDocument()
    expect(open.getByText('回答できます')).toBeInTheDocument()
  })

  it('shows the confirmed answer and why a request cannot be answered (A1)', async () => {
    await renderWithRouter(<ContributionRequestList requests={contributionRequests()} />)
    const row = within(screen.getByRole('row', { name: /#1401/ }))
    expect(row.getByText(/増額/)).toHaveTextContent('増額 6,000,000 円')
    expect(row.getByText('実行済み')).toBeInTheDocument()
  })

  it('says when no request has been sent to the organization', async () => {
    await renderWithRouter(<ContributionRequestList requests={[]} />)
    expect(screen.getByText('自社に届いている拠出の依頼はありません。')).toBeInTheDocument()
  })
})
