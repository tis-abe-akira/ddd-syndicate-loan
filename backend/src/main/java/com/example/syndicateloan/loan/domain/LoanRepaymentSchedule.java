package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * UC-019: ローンの返済予定表の行(実行済みのすべてのドローダウンの行)と、それぞれの入金を記録したか。
 *
 * @param items 返済予定表の行
 */
public record LoanRepaymentSchedule(List<RepaymentScheduleItem> items) {

    /** 同じドローダウンの行を、返済日の古い順に並べる。 */
    private static final Comparator<RepaymentScheduleItem> BY_DUE_DATE =
            Comparator.comparing(RepaymentScheduleItem::dueDate).thenComparingInt(RepaymentScheduleItem::installmentNo);

    public LoanRepaymentSchedule {
        items = List.copyOf(items);
    }

    /**
     * UC-019 step 2: 入金を記録する行。返済日が今日以前で入金のない行のうち、ドローダウンごとに返済日の最も古い行を、
     * 返済日の順に(同じ返済日ならドローダウンの順に)並べる。なければ空(A1)。
     */
    public List<RepaymentScheduleItem> recordable(LocalDate today) {
        // UC-019 BR-008: Of each drawdown only its oldest unpaid row, once it is due.
        return items.stream()
                .filter(item -> !item.paid())
                .collect(Collectors.groupingBy(RepaymentScheduleItem::drawdownId,
                        Collectors.minBy(BY_DUE_DATE)))
                .values().stream()
                .flatMap(Optional::stream)
                .filter(item -> !item.dueDate().isAfter(today))
                .sorted(Comparator.comparing(RepaymentScheduleItem::dueDate)
                        .thenComparingLong(RepaymentScheduleItem::drawdownId))
                .toList();
    }

    /**
     * UC-019 step 5: 入力した入金の形と入金日を確かめ、選んだ行を返す。
     *
     * @param today 今日(日本時間)
     * @throws InvalidInputException 直すべき項目があるとき(A3、空の項目、このローンの行でない行)
     */
    public RepaymentScheduleItem itemFor(RepaymentInput input, LocalDate today) {
        List<FieldError> errors = new ArrayList<>();
        Optional<RepaymentScheduleItem> item = Optional.empty();
        if (input.scheduleItemId() == null) {
            errors.add(new FieldError("scheduleItemId", "入金を記録する行を選んでください。"));
        } else {
            item = find(input.scheduleItemId());
            if (item.isEmpty()) {
                errors.add(new FieldError("scheduleItemId", "このローンの返済予定表の行ではありません。"));
            }
        }
        LocalDate receivedOn = input.receivedOn();
        if (receivedOn == null) {
            errors.add(new FieldError("receivedOn", "入金日を入力してください。"));
        }
        // UC-019 BR-003: The day received is today or earlier (A3).
        else if (receivedOn.isAfter(today)) {
            errors.add(new FieldError("receivedOn", "入金日は今日(" + today + ")以前にしてください。"));
        }
        // UC-019 BR-003: The day received is on or after the selected row's due date (A3). A row not yet due has no
        // such day up to today, so A7 answers for it instead.
        else if (item.isPresent() && !item.get().dueDate().isAfter(today)
                && receivedOn.isBefore(item.get().dueDate())) {
            errors.add(new FieldError("receivedOn",
                    "入金日は選んだ行の返済日(" + item.get().dueDate() + ")以降にしてください。"));
        }
        BigDecimal amount = input.amount();
        if (amount == null) {
            errors.add(new FieldError("amount", "入金額を入力してください。"));
        }
        // An amount is a whole, non-negative number of yen (C-013, the entity model).
        else if (amount.stripTrailingZeros().scale() > 0) {
            errors.add(new FieldError("amount", "入金額は円単位の整数で入力してください。"));
        } else if (amount.signum() < 0) {
            errors.add(new FieldError("amount", "入金額は0円以上にしてください。"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return item.orElseThrow();
    }

    /**
     * UC-019 step 5: 選んだ行に、この額の入金を記録できない理由。記録できるなら空。理由が重なるときは
     * {@link RepaymentBlocker} の並びの先のもの。
     */
    public Optional<RepaymentBlocker> blocker(RepaymentScheduleItem item, BigDecimal amount, LocalDate today) {
        // UC-019 BR-002 (A7): A schedule row is paid once.
        if (item.paid()) {
            return Optional.of(RepaymentBlocker.ALREADY_PAID);
        }
        // UC-019 BR-001 (A7): No payment before the due date (no prepayment).
        if (item.dueDate().isAfter(today)) {
            return Optional.of(RepaymentBlocker.NOT_DUE);
        }
        // UC-019 BR-008: A drawdown's rows are paid oldest due date first (A6).
        if (olderUnpaid(item).isPresent()) {
            return Optional.of(RepaymentBlocker.OLDER_ITEM_UNPAID);
        }
        // UC-019 BR-001: The amount is the row's principal plus interest (A2).
        if (amount.compareTo(item.payment()) != 0) {
            return Optional.of(RepaymentBlocker.AMOUNT_MISMATCH);
        }
        return Optional.empty();
    }

    /** A6: 同じドローダウンで、行より返済日の古い、入金のない行のうち最も古いもの。なければ空。 */
    public Optional<RepaymentScheduleItem> olderUnpaid(RepaymentScheduleItem item) {
        return items.stream()
                .filter(other -> other.drawdownId() == item.drawdownId() && !other.paid())
                .filter(other -> BY_DUE_DATE.compare(other, item) < 0)
                .min(BY_DUE_DATE);
    }

    /** UC-019 step 7: 行の入金を記録した後の返済予定表。 */
    public LoanRepaymentSchedule paid(long itemId) {
        if (find(itemId).isEmpty()) {
            throw new IllegalArgumentException("No schedule item " + itemId + " in the loan");
        }
        return new LoanRepaymentSchedule(items.stream()
                .map(item -> item.id() == itemId ? item.markedPaid() : item)
                .toList());
    }

    /** UC-019 BR-006: ローンのすべての行の入金を記録した。 */
    public boolean allPaid() {
        return items.stream().allMatch(RepaymentScheduleItem::paid);
    }

    /** UC-019 BR-006: 返済日を過ぎて(返済日が今日より前で)、入金のない行がある。 */
    public boolean hasPastDueUnpaid(LocalDate today) {
        return items.stream().anyMatch(item -> !item.paid() && item.dueDate().isBefore(today));
    }

    private Optional<RepaymentScheduleItem> find(long itemId) {
        return items.stream().filter(item -> item.id() == itemId).findFirst();
    }
}
