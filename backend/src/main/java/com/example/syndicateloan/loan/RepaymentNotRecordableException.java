package com.example.syndicateloan.loan;

import com.example.syndicateloan.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * UC-019 step 5: 選んだ行に入金を記録できない(A2、A6、記録済みの行、返済日の来ていない行)。何も記録していない。
 * API では 409 Conflict(business-rule)になり、画面が示す理由と、その理由に要る行を添える。
 */
public class RepaymentNotRecordableException extends BusinessRuleException {

    private final String reason;
    private final ScheduleItem scheduleItem;
    private final ScheduleItem olderUnpaidItem;

    /**
     * @param message         利用者に示す文
     * @param reason          記録できない理由(RepaymentBlocker の名前)
     * @param scheduleItem    選んだ行(A2: 行の額を示す)
     * @param olderUnpaidItem A6: 同じドローダウンの、選んだ行より返済日の古い、入金のない行のうち最も古いもの。ほかは null
     */
    public RepaymentNotRecordableException(
            String message, String reason, ScheduleItem scheduleItem, ScheduleItem olderUnpaidItem) {
        super(message);
        this.reason = reason;
        this.scheduleItem = scheduleItem;
        this.olderUnpaidItem = olderUnpaidItem;
    }

    public String reason() {
        return reason;
    }

    public ScheduleItem scheduleItem() {
        return scheduleItem;
    }

    public ScheduleItem olderUnpaidItem() {
        return olderUnpaidItem;
    }

    /**
     * 返済予定表の一行。
     *
     * @param scheduleItemId 返済予定表の行
     * @param drawdownId     行のドローダウン
     * @param installmentNo  何回目の返済か
     * @param dueDate        返済日
     * @param principal      元本の額
     * @param interest       利息の額
     * @param payment        行の額(元本と利息の合計)
     */
    public record ScheduleItem(long scheduleItemId, long drawdownId, int installmentNo, LocalDate dueDate,
            BigDecimal principal, BigDecimal interest, BigDecimal payment) {
    }
}
