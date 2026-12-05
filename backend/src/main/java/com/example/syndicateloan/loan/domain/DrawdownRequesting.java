package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.loan.ContributionRoomExceededException;
import com.example.syndicateloan.loan.ContributionRoomExceededException.Excess;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.InvalidInputException.FieldError;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** UC-016 step 8、9: 依頼が業務ルールを満たすことを確かめ、拠出の依頼額を決める。 */
public final class DrawdownRequesting {

    private DrawdownRequesting() {
    }

    /**
     * UC-016 step 8: 依頼の条件を確かめる。
     *
     * @param isBankBusinessDay 銀行営業日か
     * @throws InvalidInputException 直すべき項目があるとき(A3、A4、A5)。すべての項目をまとめて示す
     */
    public static DrawdownTerms validate(FacilityForDrawdown facility, DrawdownCapacity capacity,
            DrawdownInput input, LocalDate today, Predicate<LocalDate> isBankBusinessDay) {
        List<FieldError> errors = new ArrayList<>();

        BigDecimal amount = input.amount();
        if (amount == null) {
            errors.add(new FieldError("amount", "引き出す額を入力してください。"));
        }
        // C-013: An amount is a whole number of yen.
        else if (!isWholeYen(amount)) {
            errors.add(new FieldError("amount", "引き出す額は円単位の整数で入力してください。"));
        }
        // UC-016 BR-003: The amount drawn is at least one yen.
        else if (amount.compareTo(BigDecimal.ONE) < 0) {
            errors.add(new FieldError("amount", "引き出す額は1円以上にしてください。"));
        }
        // UC-016 BR-003: The amount drawn does not exceed the available amount (A3).
        else if (amount.compareTo(capacity.availableAmount()) > 0) {
            errors.add(new FieldError("amount", "引き出す額は利用可能額(" + yen(capacity.availableAmount())
                    + " 円)以下にしてください。"));
        }

        if (input.purpose() == null || input.purpose().isBlank()) {
            errors.add(new FieldError("purpose", "使途を入力してください。"));
        } else if (input.purpose().length() > DrawdownTerms.MAX_PURPOSE_LENGTH) {
            errors.add(new FieldError("purpose", "使途は" + DrawdownTerms.MAX_PURPOSE_LENGTH + "文字以内にしてください。"));
        }

        LocalDate date = input.drawdownDate();
        if (date == null) {
            errors.add(new FieldError("drawdownDate", "実行日を入力してください。"));
        } else {
            // UC-016 BR-004: The drawdown date is today or later (A4).
            if (date.isBefore(today)) {
                errors.add(new FieldError("drawdownDate", "実行日は今日以降にしてください。"));
            }
            // UC-016 BR-004: The drawdown date is a bank business day (A4).
            if (!isBankBusinessDay.test(date)) {
                errors.add(new FieldError("drawdownDate", "実行日は銀行営業日にしてください。"));
            }
            // UC-016 BR-004: The drawdown date is within the facility's drawdown period (A4).
            if (date.isBefore(facility.startDate()) || date.isAfter(facility.endDate())) {
                errors.add(new FieldError("drawdownDate", "実行日はファシリティの引き出せる期間("
                        + facility.startDate() + "〜" + facility.endDate() + ")の中にしてください。"));
            }
        }

        Integer term = input.termMonths();
        if (term == null) {
            errors.add(new FieldError("termMonths", "返済期間を入力してください。"));
        }
        // UC-016 BR-008: The repayment term is 1 to 600 months.
        else if (term < 1 || term > 600) {
            errors.add(new FieldError("termMonths", "返済期間は1か月から600か月にしてください。"));
        }

        RepaymentMethod method = null;
        if (input.repaymentMethod() == null || input.repaymentMethod().isBlank()) {
            errors.add(new FieldError("repaymentMethod", "返済方法を選んでください。"));
        } else {
            // UC-016 BR-008: Equal installments or a bullet payment.
            method = repaymentMethod(input.repaymentMethod());
            if (method == null) {
                errors.add(new FieldError("repaymentMethod", "返済方法は元利均等返済かバレット返済にしてください。"));
            }
        }

        BigDecimal rate = input.annualInterestRate();
        if (rate == null) {
            errors.add(new FieldError("annualInterestRate", "年利を入力してください。"));
        }
        // UC-016 BR-008: The annual interest rate is 0% to 100%.
        else if (rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0) {
            errors.add(new FieldError("annualInterestRate", "年利は0%から100%にしてください。"));
        } else if (rate.stripTrailingZeros().scale() > DrawdownTerms.MAX_RATE_SCALE) {
            errors.add(new FieldError("annualInterestRate",
                    "年利は小数第" + DrawdownTerms.MAX_RATE_SCALE + "位までにしてください。"));
        }

        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return new DrawdownTerms(amount, input.purpose(), date, rate, term, method);
    }

    /**
     * UC-016 step 9(と A6): 各参加金融機関への拠出の依頼額を決める。
     *
     * @param specified         A6 で担当者が指定した依頼額。按分に任せるなら null
     * @param registrationOrder 参加金融機関を登録の古い順に並べたもの
     * @throws ContributionRoomExceededException 按分した依頼額が余地を超え、依頼額の指定がないとき(A6 step 1)
     * @throws InvalidInputException             指定した依頼額が業務ルールを満たさないとき(A6 step 3)
     */
    public static SharePie contributions(DrawdownCapacity capacity, BigDecimal amount,
            Map<Long, BigDecimal> specified, List<Long> registrationOrder) {
        // UC-016 BR-006: The requested amounts are the amount apportioned by the facility's share pie.
        SharePie apportioned = capacity.facilitySharePie().apportion(amount, registrationOrder);
        List<Excess> excesses = capacity.excesses(apportioned);
        if (specified == null) {
            // UC-016 BR-006: an apportioned amount above a participant's room needs the lead to specify (A6).
            if (!excesses.isEmpty()) {
                throw new ContributionRoomExceededException(excesses);
            }
            return apportioned;
        }
        // UC-016 BR-006: the lead specifies the amounts only when an apportioned one exceeds a room.
        if (excesses.isEmpty()) {
            throw new InvalidInputException(List.of(new FieldError("contributions",
                    "按分した依頼額がどの参加金融機関の拠出の余地も超えないため、依頼額は指定できません。")));
        }
        return specifiedContributions(capacity, amount, specified);
    }

    /** UC-016 A6 step 3: 指定した依頼額が余地の範囲で、合計が引き出す額に等しいことを確かめる。 */
    private static SharePie specifiedContributions(
            DrawdownCapacity capacity, BigDecimal amount, Map<Long, BigDecimal> specified) {
        List<FieldError> errors = new ArrayList<>();
        for (Long organizationId : specified.keySet()) {
            if (!capacity.facilitySharePie().shares().containsKey(organizationId)) {
                errors.add(new FieldError(field(organizationId), "このファシリティの参加金融機関ではありません。"));
            }
        }
        Map<Long, BigDecimal> requested = new LinkedHashMap<>();
        capacity.contributionRooms().forEach((organizationId, room) -> {
            BigDecimal value = specified.get(organizationId);
            if (value == null) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額を入力してください。"));
            }
            // C-013: An amount is a whole number of yen.
            else if (!isWholeYen(value)) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額は円単位の整数で入力してください。"));
            } else if (value.signum() < 0) {
                errors.add(new FieldError(field(organizationId), "拠出の依頼額は0円以上にしてください。"));
            }
            // UC-016 BR-006: A specified amount stays within the participant's room.
            else if (value.compareTo(room) > 0) {
                errors.add(new FieldError(field(organizationId),
                        "拠出の依頼額は拠出の余地(" + yen(room) + " 円)以下にしてください。"));
            } else {
                requested.put(organizationId, value.setScale(0));
            }
        });
        // UC-016 BR-006: The specified amounts add up to the amount drawn.
        if (errors.isEmpty() && requested.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(amount) != 0) {
            errors.add(new FieldError("contributions",
                    "拠出の依頼額の合計を、引き出す額(" + yen(amount) + " 円)に合わせてください。"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return new SharePie(requested);
    }

    private static RepaymentMethod repaymentMethod(String value) {
        for (RepaymentMethod method : RepaymentMethod.values()) {
            if (method.name().equals(value)) {
                return method;
            }
        }
        return null;
    }

    private static String field(long organizationId) {
        return "contributions[" + organizationId + "]";
    }

    private static boolean isWholeYen(BigDecimal amount) {
        return amount.signum() == 0 || amount.stripTrailingZeros().scale() <= 0;
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
