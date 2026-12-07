package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.SharePie;
import java.util.Optional;

/** ローンのポート。 */
public interface LoanRepository {

    /** ファシリティのローンのシェアパイ。ローンがまだなければ空のシェアパイ。 */
    SharePie findSharePieByFacilityId(long facilityId);

    /** UC-018 step 5: ファシリティのローン(UC-018 BR-003: 多くても一つ)。ローンがまだなければ空。 */
    Optional<Loan> findByFacilityId(long facilityId);

    /**
     * UC-018 step 5: ローンとそのシェアパイを記録する。id がなければ作り、あれば読んだときのバージョンと比べて
     * 書き換え、バージョンを上げる。
     *
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 読んだ後に、別の操作がローンを作ったか変えたとき
     */
    void save(Loan loan);
}
