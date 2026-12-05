package com.example.syndicateloan.organization.domain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 利用組織のポート。 */
public interface OrganizationRepository {

    Map<Long, String> findNames(Collection<Long> organizationIds);

    /** 登録日時の古い順、同じなら id の順。 */
    List<Long> findIdsInRegistrationOrder(Collection<Long> organizationIds);
}
