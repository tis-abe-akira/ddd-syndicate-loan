import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { contributionProposal } from '../test/contribution'
import { renderWithRouter } from '../test/router'
import { ContributionApproval } from './ContributionApproval'

async function renderDraft(props: Partial<Parameters<typeof ContributionApproval>[0]> = {}) {
  const handlers = { onSubmit: vi.fn(), onCancel: vi.fn(), onDone: vi.fn() }
  await renderWithRouter(
    <ContributionApproval proposal={contributionProposal()} submitting={false} error={null} submitted={undefined} {...handlers} {...props} />,
  )
  return handlers
}

describe('ContributionApproval', () => {
  it('shows the answer and the amount that go into the request, and the proposed route (UC-017 step 5)', async () => {
    await renderDraft()
    expect(screen.getByRole('heading', { name: '回答の稟議を起案する' })).toBeInTheDocument()
    expect(screen.getByText(/が、稟議にかかります/)).toHaveTextContent('回答 応諾 ・ 拠出額 6,000,000 円 が、稟議にかかります。')
    expect(screen.getByLabelText('件名')).toHaveValue('ドローダウン #1401(実行日 2026-12-15)への拠出の回答')
    expect(screen.getByLabelText('承認 1 段目(課長以上)')).toHaveValue('1204')
  })

  it('submits the checked answer with the requested amount it was checked against and the drafted route (BR-004)', async () => {
    const { onSubmit } = await renderDraft()
    await userEvent.type(screen.getByLabelText('本文'), '依頼額どおり応諾します。')
    await userEvent.click(screen.getByRole('button', { name: '稟議を申請する' }))
    expect(onSubmit).toHaveBeenCalledWith({
      requestRevision: 1,
      answer: 'ACCEPTED',
      amount: 6_000_000,
      routeRuleId: 1503,
      routeRuleVersion: 0,
      title: 'ドローダウン #1401(実行日 2026-12-15)への拠出の回答',
      body: '依頼額どおり応諾します。',
      steps: [{ kind: 'MAIN', order: 1, userId: 1204 }],
    })
  })

  it('lets the user stop without drafting (A4)', async () => {
    const { onCancel, onSubmit } = await renderDraft()
    await userEvent.click(screen.getByRole('button', { name: '起案をやめる' }))
    expect(onCancel).toHaveBeenCalled()
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('shows an answer the backend refused on submitting (A2, A3)', async () => {
    await renderDraft({
      error: new ApiError(400, '回答に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'amount', message: '拠出額は、自社の拠出の余地(5,000,000 円)以下にしてください。' },
      ]),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('拠出額は、自社の拠出の余地(5,000,000 円)以下にしてください。')
  })

  it('shows why the request cannot be submitted now (A1)', async () => {
    await renderDraft({ error: new ApiError(409, '今の依頼額への回答の稟議が、すでに進んでいます。', '/problems/business-rule') })
    expect(screen.getByRole('alert')).toHaveTextContent('すでに進んでいます')
  })

  it('shows that the answer is in approval and stays pending (step 6)', async () => {
    const { onDone } = await renderDraft({ submitted: { requestId: 9, status: 'IN_APPROVAL' } })
    const status = screen.getByRole('status')
    expect(status).toHaveTextContent('稟議 #9 は承認中です。')
    expect(status).toHaveTextContent('自社の回答は、稟議の承認を待つ未回答のままです。')
    expect(within(status).getByRole('link', { name: '稟議 #9 を開く' })).toHaveAttribute('href', '/approvals/9')
    await userEvent.click(within(status).getByRole('button', { name: '依頼に戻る' }))
    expect(onDone).toHaveBeenCalled()
  })
})
