package com.example.syndicateloan.workflow;

import com.example.syndicateloan.organization.ActingUser;
import java.util.Optional;

/**
 * 稟議の公開 API(ADR-002)。業務のユースケースが、稟議の中身を決めて呼ぶ。
 * 画面から呼ぶ REST は業務の側が持つ(#41)。
 */
public interface ApprovalRequests {

    /**
     * UC-024 step 1〜4: 起案を始め、規則の案から承認経路と件名の案を作る。何も登録しない。
     *
     * @throws ApprovalForbiddenException  起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException A1、A2、A3
     */
    ProposedRoute propose(ApprovalSubject subject, ActingUser drafter);

    /**
     * UC-024 step 6〜9: 稟議を申請する。
     *
     * @throws ApprovalForbiddenException         起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException        A1、A2、A3
     * @throws InvalidApprovalDraftException      A5
     * @throws ApprovalConcurrentChangeException  A6
     */
    SubmittedApproval submit(ApprovalDraft draft, ActingUser drafter);

    /**
     * UC-028 step 1〜4: 差し戻された稟議の再申請を始め、前の回の判断と、新しい回の承認経路の案を示す。何も登録しない。
     *
     * @throws ApprovalForbiddenException  起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException UC-028 A1、A2、A3
     */
    ResubmissionProposal proposeResubmission(ApprovalSubject subject, ActingUser drafter);

    /**
     * UC-028 step 6〜9: 差し戻された稟議を、新しい回として再申請する。
     *
     * @throws ApprovalForbiddenException         起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException        UC-028 A1、A2
     * @throws InvalidApprovalDraftException      UC-028 A5(A6 で利用者が無効になったか職位が変わった段も)
     * @throws ApprovalConcurrentChangeException  UC-028 A6(稟議か規則が変わった。合う規則がなくなった場合も)
     */
    SubmittedApproval resubmit(Resubmission resubmission, ActingUser drafter);

    /**
     * UC-029 step 1〜5: 否決された稟議の再起案を始め、否決された稟議と変えた条件、承認経路の案を示す。何も登録しない。
     *
     * @throws ApprovalForbiddenException  起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException UC-029 A1、A2、A3
     */
    RedraftProposal proposeRedraft(ApprovalSubject subject, ActingUser drafter);

    /**
     * UC-029 step 7〜10: 条件を変えた新しい稟議を、否決された稟議の再起案として申請する。
     *
     * @throws ApprovalForbiddenException         起案者が業務ユーザーでない(前提条件)
     * @throws ApprovalNotAllowedException        UC-029 A1、A8
     * @throws InvalidApprovalDraftException      UC-029 A5(A6 で利用者が無効になったか職位が変わった段も)
     * @throws ApprovalConcurrentChangeException  UC-029 A6
     */
    SubmittedApproval redraft(Redraft redraft, ActingUser drafter);

    /**
     * 利用組織の、稟議の種類と対象の最後の稟議の状態。判断の途中か差し戻された稟議があればその状態、なければ最後に
     * 承認か否決された稟議の状態。稟議がなければ空。業務が、自分の対象の稟議が止まっていないか(否決か差し戻し)を
     * 知るのに使う。利用者を問わないので、業務が利用者に示すものを決める。
     */
    Optional<ApprovalStatus> latestStatus(long organizationId, String subjectType, String subjectRef);
}
