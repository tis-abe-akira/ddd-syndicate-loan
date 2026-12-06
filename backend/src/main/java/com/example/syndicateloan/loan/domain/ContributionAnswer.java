package com.example.syndicateloan.loan.domain;

/** 拠出の依頼への回答(UC-017)。PENDING は未回答で、回答の稟議が承認されるまでそのまま。 */
public enum ContributionAnswer {
    /** 未回答。 */
    PENDING,
    /** 応諾。拠出額は依頼額に等しい。 */
    ACCEPTED,
    /** 辞退。拠出額は0円。 */
    DECLINED,
    /** 増額。拠出額は依頼額より大きい。 */
    INCREASED
}
