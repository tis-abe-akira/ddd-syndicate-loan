package com.example.syndicateloan.facility.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.facility.domain.FacilityRepository;
import com.example.syndicateloan.facility.domain.FacilityStatus;
import com.example.syndicateloan.syndicate.Deals;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link Facilities} の実装。ファシリティの情報を他のモジュールに渡す。 */
@Service
@Transactional(readOnly = true)
public class FacilitiesService implements Facilities {

    private final FacilityRepository facilities;
    private final Deals deals;

    public FacilitiesService(FacilityRepository facilities, Deals deals) {
        this.facilities = facilities;
        this.deals = deals;
    }

    @Override
    public Optional<FacilityForDrawdown> findForDrawdown(long facilityId) {
        return facilities.findById(facilityId).flatMap(facility -> deals.findForFormation(facility.dealId())
                .map(deal -> new FacilityForDrawdown(
                        facility.id(),
                        facility.dealId(),
                        deal.leadOrganizationId(),
                        deal.borrowerOrganizationId(),
                        facility.currency(),
                        facility.status() == FacilityStatus.FIXED,
                        facility.period().startDate(),
                        facility.period().endDate(),
                        facility.sharePie())));
    }
}
