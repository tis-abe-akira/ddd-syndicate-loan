package com.example.syndicateloan.loan;

import com.example.syndicateloan.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * UC-018 step 4: ドローダウンを今は実行できない(A1、A2、A4、A5、A9、A10、実行済み、取り消し済み)。何も変えていない。
 * API では 409 Conflict(business-rule)になり、画面が示す理由と、その理由に要る値を添える。
 */
public class DrawdownNotExecutableException extends BusinessRuleException {

    private final String reason;
    private final LocalDate drawdownDate;
    private final List<UnconfirmedParticipant> unconfirmedParticipants;
    private final BigDecimal difference;

    /**
     * @param message                 利用者に示す文
     * @param reason                  実行できない理由(ExecutionBlocker の名前)
     * @param drawdownDate            実行日(A4、A5、A10)
     * @param unconfirmedParticipants 回答が確定していない参加金融機関(A1)
     * @param difference              確定した拠出額の合計 − 引き出す額(A2。負なら足りない)。回答がそろっていなければ null
     */
    public DrawdownNotExecutableException(String message, String reason, LocalDate drawdownDate,
            List<UnconfirmedParticipant> unconfirmedParticipants, BigDecimal difference) {
        super(message);
        this.reason = reason;
        this.drawdownDate = drawdownDate;
        this.unconfirmedParticipants = List.copyOf(unconfirmedParticipants);
        this.difference = difference;
    }

    public String reason() {
        return reason;
    }

    public LocalDate drawdownDate() {
        return drawdownDate;
    }

    public List<UnconfirmedParticipant> unconfirmedParticipants() {
        return unconfirmedParticipants;
    }

    public BigDecimal difference() {
        return difference;
    }

    /**
     * A1: 拠出の回答が確定していない参加金融機関。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     */
    public record UnconfirmedParticipant(long organizationId, String organizationName) {
    }
}
