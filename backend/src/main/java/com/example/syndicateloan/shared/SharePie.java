package com.example.syndicateloan.shared;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 参加金融機関ごとの持分を金額(円単位の整数、C-013)で持つ値(ADR-001)。比率は金額から導く。
 * ファシリティとローンがそれぞれ持ち、互いに独立して変わる。
 *
 * @param shares 参加金融機関の利用組織 id と、その持分の金額
 */
public record SharePie(Map<Long, BigDecimal> shares) {

    public SharePie {
        Objects.requireNonNull(shares, "shares");
        Map<Long, BigDecimal> copy = new LinkedHashMap<>();
        shares.forEach((organizationId, amount) -> {
            Objects.requireNonNull(organizationId, "organizationId");
            Objects.requireNonNull(amount, "amount");
            if (amount.signum() < 0) {
                throw new IllegalArgumentException("A share must not be negative: " + organizationId);
            }
            copy.put(organizationId, amount);
        });
        shares = Collections.unmodifiableMap(copy);
    }

    /** 持分の合計。 */
    public BigDecimal total() {
        return shares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 持分を持つ参加金融機関がいないとき true。 */
    public boolean isEmpty() {
        return shares.isEmpty();
    }

    /** 参加金融機関の持分。持たなければ0円。 */
    public BigDecimal shareOf(long organizationId) {
        return shares.getOrDefault(organizationId, BigDecimal.ZERO);
    }

    /**
     * 参加金融機関ごとに持分を足したシェアパイ(ADR-001: ドローダウンの拠出をローンの持分に足す)。
     * 並びはこのシェアパイの参加金融機関、続けて other にだけある参加金融機関。
     */
    public SharePie plus(SharePie other) {
        Objects.requireNonNull(other, "other");
        Map<Long, BigDecimal> sum = new LinkedHashMap<>(shares);
        other.shares.forEach((organizationId, amount) -> sum.merge(organizationId, amount, BigDecimal::add));
        return new SharePie(sum);
    }

    /**
     * 参加金融機関ごとに持分を引いたシェアパイ(ADR-001: 元本の配分をローンの持分から引く)。並びはこのシェアパイと同じ。
     *
     * @throws BusinessRuleException 引くと負になる参加金融機関があるとき(other にだけある参加金融機関を含む)
     */
    public SharePie minus(SharePie other) {
        Objects.requireNonNull(other, "other");
        Map<Long, BigDecimal> difference = new LinkedHashMap<>(shares);
        other.shares.forEach((organizationId, amount) -> {
            BigDecimal remaining = shareOf(organizationId).subtract(amount);
            if (remaining.signum() < 0) {
                throw new BusinessRuleException("持分を超える額は引けません: " + organizationId);
            }
            if (shares.containsKey(organizationId)) {
                difference.put(organizationId, remaining);
            }
        });
        return new SharePie(difference);
    }

    /**
     * 金額を持分で按分した配分(UC-016 BR-005)。配分の合計は金額に1円の差もなく等しい(NFR-001)。
     *
     * @param amount            按分する金額(円単位の整数、0円以上)
     * @param registrationOrder 参加金融機関の利用組織 id を、登録の古い順に並べたもの(端数の配り先の最後の決め手)
     * @return 持分を持つ参加金融機関ごとの配分(0円を含む)。並びはこのシェアパイと同じ
     * @throws IllegalArgumentException 金額が円単位の整数でないか負のとき、持分の合計が0円のとき
     */
    // UC-016 BR-005: Floor each exact share, then give the yen left over by fraction, share, age.
    public SharePie apportion(BigDecimal amount, List<Long> registrationOrder) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Only a whole, non-negative yen amount can be apportioned: " + amount);
        }
        BigDecimal total = total();
        if (total.signum() == 0) {
            throw new IllegalArgumentException("A pie without shares cannot apportion");
        }
        Map<Long, BigDecimal> allocated = new LinkedHashMap<>();
        Map<Long, BigDecimal> remainders = new LinkedHashMap<>();
        shares.forEach((organizationId, share) -> {
            // The exact value is amount * share / total; floor it and keep the remainder over the same total,
            // so that fractional parts compare exactly.
            BigDecimal[] division = amount.multiply(share).divideAndRemainder(total);
            allocated.put(organizationId, division[0].setScale(0));
            remainders.put(organizationId, division[1]);
        });
        BigDecimal leftover = amount.subtract(allocated.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        Comparator<Long> order = Comparator.<Long, BigDecimal>comparing(remainders::get).reversed()
                .thenComparing(Comparator.<Long, BigDecimal>comparing(shares::get).reversed())
                .thenComparingInt(organizationId -> registrationRank(registrationOrder, organizationId));
        shares.keySet().stream()
                .sorted(order)
                .limit(leftover.longValueExact())
                .forEach(organizationId -> allocated.merge(organizationId, BigDecimal.ONE, BigDecimal::add));
        return new SharePie(allocated);
    }

    private static int registrationRank(List<Long> registrationOrder, long organizationId) {
        int rank = registrationOrder.indexOf(organizationId);
        if (rank < 0) {
            throw new IllegalArgumentException("The registration order lacks the organization " + organizationId);
        }
        return rank;
    }
}
