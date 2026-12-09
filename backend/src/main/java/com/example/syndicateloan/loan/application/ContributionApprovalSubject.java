package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.ContributionReply;
import com.example.syndicateloan.loan.domain.ContributionRequest;
import com.example.syndicateloan.loan.domain.DrawdownContribution;
import com.example.syndicateloan.workflow.ApprovalSubject;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * UC-017 BR-004: 回答の稟議の種類、対象、経路属性、条件。申請({@link DrawdownContributionService})と、結果を受ける
 * {@link ContributionApprovalOutcomeListener} が、同じ形で読み書きする。
 */
final class ContributionApprovalSubject {

    /** 回答の稟議の種類。 */
    static final String SUBJECT_TYPE = "DRAWDOWN_CONTRIBUTION";

    private static final Pattern REF = Pattern.compile("drawdown-contribution:(\\d+):(\\d+):(\\d+)");
    private static final String REQUESTED_AMOUNT = "requested_amount";
    private static final String ANSWER = "answer";
    private static final String CONTRIBUTION_AMOUNT = "contribution_amount";

    private ContributionApprovalSubject() {
    }

    /** 拠出の依頼への回答を、稟議の中身にする。 */
    static ApprovalSubject of(ContributionRequest request, ContributionReply reply) {
        DrawdownContribution contribution = request.contribution();
        String subjectRef = ref(contribution);
        String title = "ドローダウン #" + request.drawdownId() + "(実行日 " + request.terms().drawdownDate()
                + ")への拠出の回答";
        // UC-017 BR-004: the route attribute is the amount; the credit score waits for its source (#91).
        Map<String, BigDecimal> attributes = Map.of("amount", reply.amount());
        // UC-017 BR-004: the conditions are the requested amount, the answer and the amount.
        Map<String, String> conditions = Map.of(
                REQUESTED_AMOUNT, contribution.requestedAmount().toPlainString(),
                ANSWER, reply.answer().name(),
                CONTRIBUTION_AMOUNT, reply.amount().toPlainString());
        return new ApprovalSubject(SUBJECT_TYPE, subjectRef, title, attributes, conditions);
    }

    /** 拠出の今の依頼額への、回答の稟議の対象。 */
    static String ref(DrawdownContribution contribution) {
        // UC-017 BR-004: the subject is the drawdown, the participant and the revision of the amount.
        return "drawdown-contribution:" + contribution.drawdownId() + ":" + contribution.organizationId() + ":"
                + contribution.requestRevision();
    }

    /** 稟議の対象が拠出の回答なら、その拠出。ほかの種類の稟議なら空。 */
    static Optional<Ref> parse(String subjectType, String subjectRef) {
        if (!SUBJECT_TYPE.equals(subjectType)) {
            return Optional.empty();
        }
        Matcher matcher = REF.matcher(subjectRef);
        if (!matcher.matches()) {
            throw new IllegalStateException("Not a contribution answer: " + subjectRef);
        }
        return Optional.of(new Ref(Long.parseLong(matcher.group(1)), Long.parseLong(matcher.group(2)),
                Integer.parseInt(matcher.group(3))));
    }

    /** 承認された稟議の条件の、回答と拠出額。 */
    static ContributionReply approvedReply(Map<String, String> conditions) {
        return new ContributionReply(ContributionAnswer.valueOf(conditions.get(ANSWER)),
                new BigDecimal(conditions.get(CONTRIBUTION_AMOUNT)));
    }

    /**
     * 回答の稟議の対象。
     *
     * @param drawdownId      ドローダウン
     * @param organizationId  参加金融機関
     * @param requestRevision 稟議にかけた依頼額の版
     */
    record Ref(long drawdownId, long organizationId, int requestRevision) {
    }
}
