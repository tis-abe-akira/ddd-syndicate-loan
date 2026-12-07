package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * ドローダウンへの、一つの参加金融機関の拠出(配分)と、その回答(DRAWDOWN_CONTRIBUTION)。
 *
 * @param drawdownId        ドローダウン
 * @param organizationId    参加金融機関
 * @param requestedAmount   拠出の依頼額
 * @param answer            回答
 * @param answeredAmount    確定した拠出額。未回答なら null
 * @param requestRevision   依頼額の版
 * @param approvalRequestId 回答の稟議。稟議にかけていなければ null
 */
public record DrawdownContribution(
        long drawdownId,
        long organizationId,
        BigDecimal requestedAmount,
        ContributionAnswer answer,
        BigDecimal answeredAmount,
        int requestRevision,
        Long approvalRequestId) {

    public DrawdownContribution {
        Objects.requireNonNull(requestedAmount, "requestedAmount");
        Objects.requireNonNull(answer, "answer");
        if (answer != ContributionAnswer.PENDING && answeredAmount == null) {
            throw new IllegalArgumentException("A confirmed answer has an answered amount");
        }
    }

    /** 回答が確定している。 */
    public boolean confirmed() {
        return answer != ContributionAnswer.PENDING;
    }

    /**
     * UC-017 step 4: 回答が業務ルールを満たすことを確かめる。
     *
     * @param answer           回答(ACCEPTED、DECLINED、INCREASED)。空なら null
     * @param amount           拠出額。空なら null
     * @param contributionRoom 自社の拠出の余地(UC-016 BR-002)
     * @throws InvalidInputException 直すべき項目があるとき(A2、A3)
     */
    public ContributionReply reply(String answer, BigDecimal amount, BigDecimal contributionRoom) {
        List<FieldError> errors = new ArrayList<>();
        ContributionAnswer chosen = null;
        if (answer == null || answer.isBlank()) {
            errors.add(new FieldError("answer", "回答を選んでください。"));
        } else {
            chosen = chosenAnswer(answer);
            if (chosen == null) {
                errors.add(new FieldError("answer", "回答は応諾、辞退、増額のいずれかにしてください。"));
            }
        }
        if (amount == null) {
            errors.add(new FieldError("amount", "拠出額を入力してください。"));
        }
        // UC-017 BR-007 (C-013): An amount is a whole number of yen.
        else if (amount.stripTrailingZeros().scale() > 0) {
            errors.add(new FieldError("amount", "拠出額は円単位の整数で入力してください。"));
        } else if (amount.signum() < 0) {
            errors.add(new FieldError("amount", "拠出額は0円以上にしてください。"));
        } else if (chosen != null) {
            mismatch(chosen, amount).ifPresent(message -> errors.add(new FieldError("amount", message)));
            // UC-017 BR-002: The amount does not exceed the participant's contribution room (A2).
            if (errors.isEmpty() && amount.compareTo(contributionRoom) > 0) {
                errors.add(new FieldError("amount",
                        "拠出額は、自社の拠出の余地(" + yen(contributionRoom) + " 円)以下にしてください。"));
            }
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return new ContributionReply(chosen, amount);
    }

    /** UC-017 step 5、6: 回答を稟議にかけた。回答は、稟議の承認を待つ未回答のまま。 */
    public DrawdownContribution underApproval(long requestId) {
        return new DrawdownContribution(drawdownId, organizationId, requestedAmount, answer, answeredAmount,
                requestRevision, requestId);
    }

    /**
     * UC-017 BR-003: 最終決裁で承認された回答の稟議で、回答を確定する。
     *
     * @param requestId        承認された稟議
     * @param approvedRevision 稟議にかけた依頼額の版
     * @param drawdownStatus   今のドローダウンの状態
     * @param approved         稟議にかけた回答と拠出額
     * @return 確定した拠出。確定しないとき(取り消されたドローダウン、指定し直す前の依頼額への稟議)は空
     */
    public Optional<DrawdownContribution> confirmedBy(
            long requestId, int approvedRevision, DrawdownStatus drawdownStatus, ContributionReply approved) {
        // UC-017 BR-003: Approved after the drawdown was cancelled (or executed), nothing is confirmed.
        if (drawdownStatus != DrawdownStatus.REQUESTED) {
            return Optional.empty();
        }
        // UC-017 BR-005: A confirmed answer is not changed.
        if (confirmed() || !Objects.equals(approvalRequestId, requestId)) {
            return Optional.empty();
        }
        // UC-017 BR-005: A request on an earlier requested amount does not confirm the answer.
        if (approvedRevision != requestRevision) {
            return Optional.empty();
        }
        // UC-017 BR-003: The confirmed amount becomes the drawdown's allocation.
        return Optional.of(new DrawdownContribution(drawdownId, organizationId, requestedAmount, approved.answer(),
                approved.amount(), requestRevision, approvalRequestId));
    }

    /**
     * UC-017 BR-003: 否決された回答の稟議から外す。回答は未回答のまま残る。別の稟議の否決なら変えない。
     */
    public Optional<DrawdownContribution> releasedFrom(long rejectedRequestId) {
        if (confirmed() || !Objects.equals(approvalRequestId, rejectedRequestId)) {
            return Optional.empty();
        }
        return Optional.of(new DrawdownContribution(drawdownId, organizationId, requestedAmount, answer,
                answeredAmount, requestRevision, null));
    }

    /**
     * UC-018 A2 step 4: リード銀行が依頼額を指定し直した拠出。依頼額の版が1増え、回答は未回答に戻り、
     * 回答の稟議から外れる(UC-017 BR-005: 前の版への稟議は、承認されても回答を確定しない)。
     */
    public DrawdownContribution respecified(BigDecimal newRequestedAmount) {
        // UC-018 BR-011: Specifying again bumps the revision and resets the answer (UC-017 BR-005).
        return new DrawdownContribution(drawdownId, organizationId, newRequestedAmount, ContributionAnswer.PENDING,
                null, requestRevision + 1, null);
    }

    // UC-017 BR-001: accepted = requested, declined = 0 yen, increased > requested (A3).
    // UC-017 BR-006: A participant asked for 0 yen answers by the same rule.
    private Optional<String> mismatch(ContributionAnswer chosen, BigDecimal amount) {
        return switch (chosen) {
            case ACCEPTED -> amount.compareTo(requestedAmount) == 0 ? Optional.empty()
                    : Optional.of("応諾の拠出額は、依頼額(" + yen(requestedAmount) + " 円)にしてください。");
            case DECLINED -> amount.signum() == 0 ? Optional.empty()
                    : Optional.of("辞退の拠出額は0円にしてください。");
            case INCREASED -> amount.compareTo(requestedAmount) > 0 ? Optional.empty()
                    : Optional.of("増額の拠出額は、依頼額(" + yen(requestedAmount) + " 円)より大きくしてください。");
            case PENDING -> throw new IllegalStateException("PENDING is not an answer to choose");
        };
    }

    private static ContributionAnswer chosenAnswer(String answer) {
        return switch (answer) {
            case "ACCEPTED" -> ContributionAnswer.ACCEPTED;
            case "DECLINED" -> ContributionAnswer.DECLINED;
            case "INCREASED" -> ContributionAnswer.INCREASED;
            default -> null;
        };
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
