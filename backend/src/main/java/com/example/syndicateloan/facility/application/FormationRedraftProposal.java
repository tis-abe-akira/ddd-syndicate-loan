package com.example.syndicateloan.facility.application;

import com.example.syndicateloan.workflow.RedraftProposal;

/**
 * UC-015 A4(UC-029 step 2〜5): 否決された組成の稟議と、直したファシリティで変えた条件、承認経路の案。
 *
 * @param facilityId      直したファシリティ
 * @param facilityVersion ファシリティのバージョン。再起案のときに送り返す
 * @param redraft         否決された稟議と、変えた条件、承認経路の案
 */
public record FormationRedraftProposal(long facilityId, int facilityVersion, RedraftProposal redraft) {
}
