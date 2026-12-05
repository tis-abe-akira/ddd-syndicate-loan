import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { approvalView } from '../test/approvals'
import { DecisionPanel } from './DecisionPanel'

function renderPanel(props: Partial<Parameters<typeof DecisionPanel>[0]> = {}) {
  const handlers = { onDecide: vi.fn(), onReload: vi.fn() }
  render(<DecisionPanel view={approvalView()} submitting={false} error={null} decided={undefined} {...handlers} {...props} />)
  return handlers
}

describe('DecisionPanel', () => {
  it('approves without a comment, sending back the version the request was opened at (UC-026 steps 3, 4)', async () => {
    const { onDecide } = renderPanel()
    expect(screen.getByRole('heading', { name: '承認する' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '判断を確定する' })).toBeDisabled()
    await userEvent.click(screen.getByLabelText('承認'))
    await userEvent.click(screen.getByRole('button', { name: '判断を確定する' }))
    expect(onDecide).toHaveBeenCalledWith({ decision: 'APPROVE', comment: null, viewedVersion: 3 })
  })

  it('sends back with a comment (UC-026 A3)', async () => {
    const { onDecide } = renderPanel()
    await userEvent.click(screen.getByLabelText('差し戻し'))
    await userEvent.type(screen.getByLabelText('コメント(差し戻しと否決では必須)'), '根拠を足してください')
    await userEvent.click(screen.getByRole('button', { name: '判断を確定する' }))
    expect(onDecide).toHaveBeenCalledWith({ decision: 'SEND_BACK', comment: '根拠を足してください', viewedVersion: 3 })
  })

  it('names the consultation while the request is in consultation (UC-025)', () => {
    renderPanel({ view: approvalView({ status: 'IN_CONSULTATION' }) })
    expect(screen.getByRole('heading', { name: '合議する' })).toBeInTheDocument()
  })

  it('shows the missing comment next to the comment (A5)', () => {
    renderPanel({
      error: new ApiError(400, '判断に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'comment', message: '差し戻しと否決には、理由のコメントを入力してください。' },
      ]),
    })
    expect(screen.getByLabelText('コメント(差し戻しと否決では必須)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText('差し戻しと否決には、理由のコメントを入力してください。')).toBeInTheDocument()
  })

  it('asks to open the request again when it changed meanwhile (A6)', async () => {
    const { onReload } = renderPanel({
      error: new ApiError(409, '稟議が、別の操作で変わりました。開き直してください。', '/problems/concurrent-change'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('別の操作で変わりました')
    await userEvent.click(screen.getByRole('button', { name: '開き直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('says why the user cannot decide now (A2)', () => {
    renderPanel({ view: approvalView({ blockedReason: 'NOT_YOUR_TURN' }) })
    expect(screen.getByRole('status')).toHaveTextContent('あなたの段より前の段が、まだ承認していません。')
    expect(screen.queryByRole('button', { name: '判断を確定する' })).not.toBeInTheDocument()
  })

  it('shows nothing to a user with no step to decide, such as the drafter or a reportee (A2)', () => {
    const { container } = render(
      <DecisionPanel view={approvalView({ blockedReason: 'NOT_ASSIGNED' })} submitting={false} error={null}
        decided={undefined} onDecide={vi.fn()} onReload={vi.fn()} />,
    )
    expect(container).toBeEmptyDOMElement()
  })

  it('shows the decision recorded and the request’s state (step 8)', () => {
    renderPanel({ decided: approvalView({ status: 'APPROVED' }) })
    expect(screen.getByRole('status')).toHaveTextContent('稟議は承認済です。')
  })
})
