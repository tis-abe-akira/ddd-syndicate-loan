package com.example.syndicateloan.workflow;

import java.util.List;

/**
 * UC-029 step 2〜5: 否決された稟議と、変えた稟議の条件と、新しい稟議の承認経路の案。
 *
 * @param rejected          否決された稟議(各段の判断とコメント、稟議の条件を含む)
 * @param changedConditions 否決された稟議から変えた稟議の条件の名前(名前の順)
 * @param route             規則の案から作った承認経路と、業務が決めた件名の案
 */
public record RedraftProposal(ApprovalView rejected, List<String> changedConditions, ProposedRoute route) {

    public RedraftProposal {
        changedConditions = List.copyOf(changedConditions);
    }
}
