package com.example.syndicateloan.organization;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 利用組織を、他のモジュールに見せる公開 API。 */
public interface Organizations {

    /** 利用組織の id と会社名。存在しない id は含まない。 */
    Map<Long, String> namesOf(Collection<Long> organizationIds);

    /** 利用組織の id を、登録の古い順(登録日時、同じなら id の順)に並べる。存在しない id は含まない。 */
    List<Long> inRegistrationOrder(Collection<Long> organizationIds);
}
