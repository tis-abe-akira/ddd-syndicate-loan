package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.SharePie;

/** ローンのポート。 */
public interface LoanRepository {

    /** ファシリティのローンのシェアパイ。ローンがまだなければ空のシェアパイ。 */
    SharePie findSharePieByFacilityId(long facilityId);
}
