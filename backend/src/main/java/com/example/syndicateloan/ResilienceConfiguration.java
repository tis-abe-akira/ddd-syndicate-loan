package com.example.syndicateloan;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/** 外部サービスの呼び出しの一時的な失敗を、Spring Framework の {@code @Retryable} でリトライする(ADR-004)。 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ResilienceConfiguration {
}
