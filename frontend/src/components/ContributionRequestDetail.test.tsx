import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { contributionView } from '../test/contribution'
import { renderWithRouter } from '../test/router'
import { ContributionRequestDetail } from './ContributionRequestDetail'

async function renderDetail(props: Partial<Parameters<typeof ContributionRequestDetail>[0]> = {}) {
  const handlers = { onPropose: vi.fn(), onReload: vi.fn() }
  await renderWithRouter(
    <ContributionRequestDetail view={contributionView()} proposing={false} error={null} {...handlers} {...props} />,
  )
  return handlers
}

const stat = (label: string) => screen.getByRole('group', { name: label })

describe('ContributionRequestDetail', () => {
  it('shows the drawdown, the amount requested of the organization and its contribution room (UC-017 step 2)', async () => {
    await renderDetail()
    expect(stat('ドローダウンの額')).toHaveTextContent('15,000,000 円')
    expect(stat('自社への拠出の依頼額')).toHaveTextContent('6,000,000 円')
    expect(stat('自社の拠出の余地')).toHaveTextContent('8,000,000 円')
    const terms = screen.getByRole('region', { name: '拠出の依頼' })
    expect(terms).toHaveTextContent('実行日 2026年12月15日')
    expect(terms).toHaveTextContent('年利 1.25%')
    expect(terms).toHaveTextContent('返済期間 36 か月')
    expect(terms).toHaveTextContent('バレット返済')
    expect(terms).toHaveTextContent('自社の回答: 未回答')
  })

  it('sends the chosen answer and amount with the requested amount it showed (steps 3, 4)', async () => {
    const { onPropose } = await renderDetail()
    await userEvent.click(screen.getByLabelText('増額'))
    await userEvent.type(screen.getByLabelText('拠出額(円)'), '7,000,000')
    await userEvent.click(screen.getByRole('button', { name: '回答の稟議を起案する' }))
    expect(onPropose).toHaveBeenCalledWith({ requestRevision: 1, answer: 'INCREASED', amount: 7_000_000 })
  })

  it('leaves an empty answer to the backend to report', async () => {
    const { onPropose } = await renderDetail()
    await userEvent.click(screen.getByRole('button', { name: '回答の稟議を起案する' }))
    expect(onPropose).toHaveBeenCalledWith({ requestRevision: 1, answer: null, amount: null })
  })

  it('stops an amount that is not a number before sending it', async () => {
    const { onPropose } = await renderDetail()
    await userEvent.click(screen.getByLabelText('応諾'))
    await userEvent.type(screen.getByLabelText('拠出額(円)'), '六百万')
    await userEvent.click(screen.getByRole('button', { name: '回答の稟議を起案する' }))
    expect(onPropose).not.toHaveBeenCalled()
    expect(screen.getByLabelText('拠出額(円)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText('数値で入力してください。')).toBeInTheDocument()
  })

  it('shows the contribution room next to an amount beyond it (A2)', async () => {
    await renderDetail({
      error: new ApiError(400, '回答に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'amount', message: '拠出額は、自社の拠出の余地(8,000,000 円)以下にしてください。' },
      ]),
    })
    expect(screen.getByLabelText('拠出額(円)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('拠出額(円)')).toHaveAccessibleDescription('拠出額は、自社の拠出の余地(8,000,000 円)以下にしてください。')
  })

  it('shows that the answer and the amount do not match (A3)', async () => {
    await renderDetail({
      error: new ApiError(400, '回答に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'amount', message: '辞退の拠出額は0円にしてください。' },
      ]),
    })
    expect(screen.getByLabelText('拠出額(円)')).toHaveAccessibleDescription('辞退の拠出額は0円にしてください。')
  })

  it('shows a missing answer next to the choices', async () => {
    await renderDetail({
      error: new ApiError(400, '回答に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'answer', message: '回答を選んでください。' },
      ]),
    })
    expect(screen.getByRole('group', { name: '回答' })).toHaveAccessibleDescription('回答を選んでください。')
  })

  it('asks to open the request again when the requested amount was specified again (BR-005)', async () => {
    const { onReload } = await renderDetail({
      error: new ApiError(409, '拠出の依頼額が指定し直されました。依頼を開き直してください。', '/problems/concurrent-change'),
    })
    const alert = screen.getByRole('alert')
    expect(alert).toHaveTextContent('指定し直されました')
    await userEvent.click(within(alert).getByRole('button', { name: '依頼を開き直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('shows why the request became unanswerable after it was opened (A1)', async () => {
    await renderDetail({
      error: new ApiError(409, 'ドローダウンが取り消されたため、拠出を回答できません。', '/problems/business-rule'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('ドローダウンが取り消されたため')
  })

  it.each([
    ['DRAWDOWN_CANCELLED', 'ドローダウンが取り消されたため、拠出を回答できません。'],
    ['DRAWDOWN_EXECUTED', 'ドローダウンが実行されたため、拠出を回答できません。'],
  ] as const)('says a request on a %s drawdown cannot be answered, and offers no answer (A1)', async (reason, message) => {
    await renderDetail({ view: contributionView({ blockedReason: reason }) })
    expect(screen.getByRole('status')).toHaveTextContent(message)
    expect(screen.queryByRole('button', { name: '回答の稟議を起案する' })).not.toBeInTheDocument()
  })

  it('shows the confirmed answer, which cannot be changed (A1, BR-005)', async () => {
    await renderDetail({
      view: contributionView({ answer: 'INCREASED', answeredAmount: 7_000_000, approvalRequestId: 9, blockedReason: 'ANSWER_CONFIRMED' }),
    })
    expect(screen.getByRole('status')).toHaveTextContent('確定した回答は変えられません。')
    expect(screen.getByRole('region', { name: '拠出の依頼' })).toHaveTextContent('自社の回答: 増額 ・ 拠出額 7,000,000 円')
    expect(screen.queryByRole('button', { name: '回答の稟議を起案する' })).not.toBeInTheDocument()
  })

  it('shows that the answer is in approval, with a way to its request (step 6, A1)', async () => {
    await renderDetail({ view: contributionView({ approvalRequestId: 9, blockedReason: 'APPROVAL_IN_PROGRESS' }) })
    const status = screen.getByRole('status')
    expect(status).toHaveTextContent('自社の回答は稟議にかかっています。稟議の承認を待つ未回答のままです。')
    expect(within(status).getByRole('link', { name: '回答の稟議 #9 を開く' })).toHaveAttribute('href', '/approvals/9')
    expect(screen.queryByRole('button', { name: '回答の稟議を起案する' })).not.toBeInTheDocument()
  })
})
