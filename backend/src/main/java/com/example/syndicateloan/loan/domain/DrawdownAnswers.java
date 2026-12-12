package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * UC-018: ドローダウンと、各参加金融機関の拠出の依頼額と回答。リード銀行が実行・取り消し・依頼額の指定し直しを
 * 決めるのに使う。
 *
 * @param id            ドローダウン
 * @param facilityId    引き出し元のファシリティ
 * @param terms         ドローダウンの条件
 * @param status        状態
 * @param executedAt    実行した日時。実行していなければ null
 * @param version       楽観的排他制御のバージョン(読んだときの値)
 * @param contributions 参加金融機関ごとの拠出と回答(参加金融機関の id の順)
 */
public record DrawdownAnswers(
        long id,
        long facilityId,
        DrawdownTerms terms,
        DrawdownStatus status,
        LocalDateTime executedAt,
        int version,
        List<DrawdownContribution> contributions) {

    /** 依頼額の版の上限(エンティティモデル)。 */
    private static final int MAX_REQUEST_REVISION = 999;

    public DrawdownAnswers {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(status, "status");
        contributions = List.copyOf(contributions);
        if (status == DrawdownStatus.EXECUTED && executedAt == null) {
            throw new IllegalArgumentException("An executed drawdown has the time it was executed");
        }
    }

    /** A1: 回答が確定していない参加金融機関の拠出。 */
    public List<DrawdownContribution> unconfirmed() {
        return contributions.stream().filter(c -> !c.confirmed()).toList();
    }

    /** すべての参加金融機関の回答が確定している(UC-017 BR-003: 回答がそろった)。 */
    public boolean answersComplete() {
        return contributions.stream().allMatch(DrawdownContribution::confirmed);
    }

    /** step 2: 確定した拠出額の合計(確定していない回答は数えない)。 */
    public BigDecimal confirmedTotal() {
        return contributions.stream().filter(DrawdownContribution::confirmed)
                .map(DrawdownContribution::answeredAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** A2 step 1: 確定した拠出額の合計から引き出す額を引いた額。負なら足りない額、正なら超える額。 */
    public BigDecimal difference() {
        return confirmedTotal().subtract(terms.amount());
    }

    /**
     * UC-018 step 4: 今、実行できない理由。実行できるなら空。理由が重なるときは {@link ExecutionBlocker} の並びの
     * 先のもの。
     */
    public Optional<ExecutionBlocker> executionBlocker(ExecutionCircumstances circumstances) {
        if (status == DrawdownStatus.EXECUTED) {
            return Optional.of(ExecutionBlocker.DRAWDOWN_EXECUTED);
        }
        if (status == DrawdownStatus.CANCELLED) {
            return Optional.of(ExecutionBlocker.DRAWDOWN_CANCELLED);
        }
        LocalDate today = circumstances.today();
        // UC-018 BR-010: A request past its drawdown date is not executed, only cancelled (A5).
        if (today.isAfter(terms.drawdownDate())) {
            return Optional.of(ExecutionBlocker.PAST_DRAWDOWN_DATE);
        }
        // UC-018 BR-002: A drawdown date that is no longer a bank business day is not executed, only cancelled (A10).
        if (!circumstances.drawdownDateIsBusinessDay()) {
            return Optional.of(ExecutionBlocker.DRAWDOWN_DATE_NOT_BUSINESS_DAY);
        }
        // UC-018 BR-001: Every participant's answer is confirmed (A1).
        if (!answersComplete()) {
            return Optional.of(ExecutionBlocker.UNCONFIRMED_ANSWERS);
        }
        // UC-018 BR-001: The confirmed contributions add up to the amount drawn (A2, A3).
        if (difference().signum() != 0) {
            return Optional.of(ExecutionBlocker.AMOUNT_MISMATCH);
        }
        // UC-018 BR-005: The terms make a repayment schedule (A9).
        if (!RepaymentSchedule.canBeMade(terms)) {
            return Optional.of(ExecutionBlocker.SCHEDULE_NOT_POSSIBLE);
        }
        // UC-018 BR-002: A drawdown is executed on its drawdown date, not before (A4).
        if (today.isBefore(terms.drawdownDate())) {
            return Optional.of(ExecutionBlocker.BEFORE_DRAWDOWN_DATE);
        }
        return Optional.empty();
    }

    /**
     * UC-018 BR-011: 今、依頼額を指定し直せる。確定した拠出額の合計が引き出す額と違うとき(A2)と、回答の稟議が否決
     * されたか差し戻された参加金融機関がいるとき(A1)。
     */
    public boolean respecifiable(ExecutionCircumstances circumstances) {
        return switch (executionBlocker(circumstances).orElse(null)) {
            // UC-018 BR-011: the confirmed total differs from the amount drawn (A2).
            case AMOUNT_MISMATCH -> true;
            // UC-018 BR-011: a participant's answer is stuck in a rejected or sent-back approval (A1).
            case UNCONFIRMED_ANSWERS -> unconfirmed().stream()
                    .anyMatch(c -> circumstances.stalledAnswers().contains(c.organizationId()));
            case null, default -> false;
        };
    }

    /** step 5: 参加金融機関ごとの確定した拠出額。すべての回答が確定しているときだけ。 */
    public SharePie confirmedAllocation() {
        if (!answersComplete()) {
            throw new IllegalStateException("Not every answer is confirmed");
        }
        Map<Long, BigDecimal> allocation = new LinkedHashMap<>();
        contributions.forEach(c -> allocation.put(c.organizationId(), c.answeredAmount()));
        return new SharePie(allocation);
    }

    /** step 7: 実行済みにしたドローダウン。バージョンは読んだときのまま(記録するときに比べる)。 */
    public DrawdownAnswers executed(LocalDateTime at) {
        if (status != DrawdownStatus.REQUESTED) {
            throw new IllegalStateException("Only a requested drawdown is executed");
        }
        return new DrawdownAnswers(id, facilityId, terms, DrawdownStatus.EXECUTED, at, version, contributions);
    }

    /**
     * A3、A5、A6: 取り消し済みにしたドローダウン。バージョンは読んだときのまま(記録するときに比べる)。
     *
     * @throws BusinessRuleException 依頼中でないとき
     */
    public DrawdownAnswers cancelled() {
        // UC-018 BR-010: A requested drawdown can be cancelled any time before it is executed.
        if (status != DrawdownStatus.REQUESTED) {
            throw new BusinessRuleException(status == DrawdownStatus.EXECUTED
                    ? "ドローダウンは実行済みのため、取り消せません。"
                    : "ドローダウンはすでに取り消されています。");
        }
        return new DrawdownAnswers(id, facilityId, terms, DrawdownStatus.CANCELLED, null, version, contributions);
    }

    /**
     * A1 step 2、A2 step 2〜4: 担当者が指定し直した依頼額を確かめ、依頼額を変えた参加金融機関の拠出を返す。依頼額が
     * 今と同じ参加金融機関は、依頼額を変えない参加金融機関として、回答のまま残る。
     *
     * @param specified     参加金融機関ごとの、指定し直した後の依頼額(すべての参加金融機関)
     * @param capacity      ファシリティとローンのシェアパイ(拠出の余地)
     * @param circumstances 今日、実行日が銀行営業日か、回答の稟議が止まった参加金融機関
     * @return 依頼額を変えた参加金融機関の拠出(版が1増え、回答は未回答)。変えた参加金融機関がなければ空
     * @throws BusinessRuleException 今は指定し直せないとき(BR-011 の A1、A2 のどちらでもない)
     * @throws InvalidInputException 指定し直した依頼額が BR-011 を満たさないとき(A2 step 3)
     */
    public List<DrawdownContribution> respecify(
            Map<Long, BigDecimal> specified, DrawdownCapacity capacity, ExecutionCircumstances circumstances) {
        // UC-018 BR-011: specifying again is for a total that does not match (A2) or a stuck answer (A1).
        if (!respecifiable(circumstances)) {
            throw new BusinessRuleException(notRespecifiable(executionBlocker(circumstances).orElse(null)));
        }
        List<FieldError> errors = new ArrayList<>();
        for (Long organizationId : specified.keySet()) {
            if (contributions.stream().noneMatch(c -> c.organizationId() == organizationId)) {
                errors.add(new FieldError(field(organizationId), "このドローダウンの参加金融機関ではありません。"));
            }
        }
        List<DrawdownContribution> changed = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (DrawdownContribution contribution : contributions) {
            long organizationId = contribution.organizationId();
            BigDecimal value = specified.get(organizationId);
            if (value == null) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額を入力してください。"));
            }
            // C-013: An amount is a whole number of yen.
            else if (value.signum() != 0 && value.stripTrailingZeros().scale() > 0) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額は円単位の整数で入力してください。"));
            } else if (value.signum() < 0) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額は0円以上にしてください。"));
            }
            // UC-018 BR-011: Each requested amount stays within the participant's contribution room.
            else if (value.compareTo(capacity.contributionRoom(organizationId)) > 0) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額は拠出の余地("
                        + yen(capacity.contributionRoom(organizationId)) + " 円)以下にしてください。"));
            } else if (value.compareTo(contribution.requestedAmount()) == 0) {
                // UC-018 BR-011: The same amount as now is not a change. An unchanged participant counts with its
                // confirmed contribution, or with its requested amount while its answer is not confirmed.
                total = total.add(contribution.confirmed() ? contribution.answeredAmount() : contribution.requestedAmount());
            } else if (contribution.requestRevision() >= MAX_REQUEST_REVISION) {
                errors.add(new FieldError(field(organizationId), "この参加金融機関の依頼額は、これ以上指定し直せません。"));
            } else {
                changed.add(contribution.respecified(value.setScale(0)));
                total = total.add(value);
            }
        }
        // UC-018 BR-011: The unchanged amounts plus the new requested amounts equal the amount drawn.
        if (errors.isEmpty() && total.compareTo(terms.amount()) != 0) {
            errors.add(new FieldError("contributions", "依頼額を変えない参加金融機関の拠出額(回答が確定していなければ"
                    + "依頼額)と、指定し直した依頼額の合計(" + yen(total) + " 円)を、引き出す額(" + yen(terms.amount())
                    + " 円)に合わせてください。"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return changed;
    }

    private static String notRespecifiable(ExecutionBlocker blocker) {
        if (blocker == null) {
            return "確定した拠出額の合計が引き出す額に等しいため、依頼額を指定し直す必要はありません。";
        }
        return switch (blocker) {
            case DRAWDOWN_EXECUTED -> "ドローダウンは実行済みのため、依頼額を指定し直せません。";
            case DRAWDOWN_CANCELLED -> "ドローダウンは取り消されたため、依頼額を指定し直せません。";
            case PAST_DRAWDOWN_DATE -> "実行日を過ぎたため、依頼額を指定し直せません。取り消すだけです。";
            case DRAWDOWN_DATE_NOT_BUSINESS_DAY -> "実行日が銀行営業日でなくなったため、依頼額を指定し直せません。"
                    + "取り消すだけです。";
            case UNCONFIRMED_ANSWERS -> "拠出の回答が確定していない参加金融機関の回答の稟議が、否決も差し戻しもされて"
                    + "いないため、まだ依頼額を指定し直せません。";
            case AMOUNT_MISMATCH -> throw new IllegalStateException("A mismatching total can be specified again");
            case SCHEDULE_NOT_POSSIBLE, BEFORE_DRAWDOWN_DATE ->
                    "確定した拠出額の合計が引き出す額に等しいため、依頼額を指定し直す必要はありません。";
        };
    }

    private static String field(long organizationId) {
        return "contributions[" + organizationId + "]";
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
