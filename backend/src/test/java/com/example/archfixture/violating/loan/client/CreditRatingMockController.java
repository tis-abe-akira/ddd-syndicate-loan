package com.example.archfixture.violating.loan.client;

import org.springframework.web.bind.annotation.RestController;

/** 違反: 外部サービスのモックが、プロファイルを限らずに動く。 */
@RestController
public class CreditRatingMockController {
}
