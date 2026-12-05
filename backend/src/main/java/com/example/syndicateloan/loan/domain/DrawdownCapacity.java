package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.loan.ContributionRoomExceededException.Excess;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ファシリティから今引き出せる額と、参加金融機関ごとの拠出の余地。
 *
 * @param facilitySharePie ファシリティのシェアパイ
 * @param loanSharePie     ローンのシェアパイ。ローンがまだなければ空
 */
public record DrawdownCapacity(SharePie facilitySharePie, SharePie loanSharePie) {

    public DrawdownCapacity {
        Objects.requireNonNull(facilitySharePie, "facilitySharePie");
        Objects.requireNonNull(loanSharePie, "loanSharePie");
    }

    // UC-016 BR-001: The available amount is the commitment minus the loan's principal balance.
    public BigDecimal availableAmount() {
        return facilitySharePie.total().subtract(loanSharePie.total());
    }

    // UC-016 BR-002: A participant's room is its facility share minus its loan share.
    public BigDecimal contributionRoom(long organizationId) {
        return facilitySharePie.shareOf(organizationId).subtract(loanSharePie.shareOf(organizationId));
    }

    /** 参加金融機関ごとの拠出の余地。並びはファシリティのシェアパイと同じ。 */
    public Map<Long, BigDecimal> contributionRooms() {
        Map<Long, BigDecimal> rooms = new LinkedHashMap<>();
        facilitySharePie.shares().keySet().forEach(id -> rooms.put(id, contributionRoom(id)));
        return rooms;
    }

    /** UC-016 A6: 拠出の余地を超える依頼額と、その超える額。 */
    public List<Excess> excesses(SharePie requested) {
        List<Excess> excesses = new ArrayList<>();
        requested.shares().forEach((organizationId, amount) -> {
            BigDecimal room = contributionRoom(organizationId);
            if (amount.compareTo(room) > 0) {
                excesses.add(new Excess(organizationId, amount, room, amount.subtract(room)));
            }
        });
        return excesses;
    }
}
