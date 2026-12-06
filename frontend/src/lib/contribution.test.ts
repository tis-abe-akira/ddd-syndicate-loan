import { answerLabel, drawdownIdOf, EMPTY_ANSWER, toAnswerRequest } from './contribution'

describe('contribution', () => {
  it('sends the answer and the amount with the revision of the requested amount shown (UC-017 step 4, BR-005)', () => {
    expect(toAnswerRequest({ requestRevision: 2 }, { answer: 'DECLINED', amount: '0' })).toEqual({
      request: { requestRevision: 2, answer: 'DECLINED', amount: 0 },
    })
    expect(toAnswerRequest({ requestRevision: 1 }, { answer: 'INCREASED', amount: '7,000,000' })).toEqual({
      request: { requestRevision: 1, answer: 'INCREASED', amount: 7_000_000 },
    })
  })

  it('leaves an empty answer and amount to the backend', () => {
    expect(toAnswerRequest({ requestRevision: 1 }, EMPTY_ANSWER)).toEqual({
      request: { requestRevision: 1, answer: null, amount: null },
    })
  })

  it('stops an amount that is not a number', () => {
    expect(toAnswerRequest({ requestRevision: 1 }, { answer: 'ACCEPTED', amount: '6百万' })).toEqual({
      errors: { amount: '数値で入力してください。' },
    })
  })

  it('names the answers the way the participant reads them', () => {
    expect(['PENDING', 'ACCEPTED', 'DECLINED', 'INCREASED'].map(answerLabel)).toEqual(['未回答', '応諾', '辞退', '増額'])
  })

  it('reads the drawdown a notice is about (UC-031 A5)', () => {
    expect(drawdownIdOf('drawdown:1401')).toBe(1401)
    expect(drawdownIdOf('approval-request:7')).toBeUndefined()
    expect(drawdownIdOf(null)).toBeUndefined()
  })
})
