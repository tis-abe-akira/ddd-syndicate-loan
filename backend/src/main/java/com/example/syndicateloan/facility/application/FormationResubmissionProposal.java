package com.example.syndicateloan.facility.application;

import com.example.syndicateloan.workflow.ResubmissionProposal;

/**
 * UC-015 A11(UC-028 step 2〜4): 差し戻された組成の稟議と、直したファシリティで作った新しい回の承認経路の案。
 *
 * @param facilityId      直したファシリティ
 * @param facilityVersion ファシリティのバージョン。再申請のときに送り返す
 * @param resubmission    差し戻された稟議と、新しい回の承認経路の案
 */
public record FormationResubmissionProposal(long facilityId, int facilityVersion, ResubmissionProposal resubmission) {
}
