package com.example.archfixture.violating.loan.client;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.RestController;

/** 違反: 外部サービスのモックが、dev と test 以外のプロファイルでも動く。 */
@RestController
@Profile("!prod")
public class RateIndexMockController {
}
