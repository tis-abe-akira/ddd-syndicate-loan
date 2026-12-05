package com.example.syndicateloan.facility;

import java.util.Optional;

/** ファシリティを、他のモジュールに見せる公開 API。 */
public interface Facilities {

    /** UC-016: ドローダウンに要るファシリティの情報。ファシリティがなければ空。 */
    Optional<FacilityForDrawdown> findForDrawdown(long facilityId);
}
