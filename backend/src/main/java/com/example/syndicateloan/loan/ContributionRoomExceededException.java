package com.example.syndicateloan.loan;

import com.example.syndicateloan.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.util.List;

/**
 * UC-016 A6: 按分した拠出の依頼額が、ある参加金融機関の拠出の余地を超える。担当者が依頼額を指定し直す。
 * API では 409 Conflict になり、余地を超える参加金融機関と、その超える額を添える。
 */
public class ContributionRoomExceededException extends BusinessRuleException {

    private final List<Excess> excesses;

    public ContributionRoomExceededException(List<Excess> excesses) {
        super("按分した拠出の依頼額が、拠出の余地を超える参加金融機関があります。"
                + "各参加金融機関の依頼額を、余地の範囲で、合計が引き出す額になるように指定してください。");
        this.excesses = List.copyOf(excesses);
    }

    public List<Excess> excesses() {
        return excesses;
    }

    /**
     * 拠出の余地を超える参加金融機関。
     *
     * @param organizationId   参加金融機関
     * @param requestedAmount  按分した依頼額
     * @param contributionRoom 拠出の余地
     * @param excessAmount     余地を超える額
     */
    public record Excess(
            long organizationId, BigDecimal requestedAmount, BigDecimal contributionRoom, BigDecimal excessAmount) {
    }
}
