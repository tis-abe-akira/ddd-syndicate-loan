package com.example.syndicateloan.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.SyndicateLoanApplication;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/** Spring Modulith でモジュールの境界を確かめる(循環しない、他モジュールの内部を参照しない)。 */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(SyndicateLoanApplication.class);

    @Test
    void modulesAreTheOnesTheArchitectureNames() {
        assertThat(modules.stream().map(ApplicationModule::getDisplayName))
                .containsExactlyInAnyOrder(
                        "organization", "workflow", "notification", "party", "syndicate",
                        "facility", "loan", "fee", "transaction", "shared");
    }

    @Test
    void moduleBoundariesAreRespected() {
        modules.verify();
    }

    /**
     * loan が使ってよいモジュール。ドローダウン(UC-016)は、ファシリティのシェアパイ(facility)、操作する利用者と
     * 参加金融機関の利用者(organization)、拠出の依頼のお知らせ(notification の公開 API)、銀行営業日と共通の値
     * (shared)を使う。拠出の回答(UC-017)は、回答の稟議の申請と結果のイベント(workflow の公開 API、ADR-002)を使う。
     * 新しい依存は、ここに先に足してから実装する。
     */
    @Test
    void loanDependsOnlyOnTheModulesItIsAllowedToUse() {
        ApplicationModule loan = modules.getModuleByName("loan").orElseThrow();

        assertThat(loan.getDirectDependencies(modules).uniqueModules().map(ApplicationModule::getDisplayName))
                .isSubsetOf("facility", "organization", "notification", "workflow", "shared");
    }
}
