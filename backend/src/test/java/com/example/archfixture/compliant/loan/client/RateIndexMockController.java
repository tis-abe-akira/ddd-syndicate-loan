package com.example.archfixture.compliant.loan.client;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.RestController;

/** 適合: 外部サービスのモックは、dev と test のプロファイルだけで動く。 */
@RestController
@Profile({"dev", "test"})
public class RateIndexMockController {
}
