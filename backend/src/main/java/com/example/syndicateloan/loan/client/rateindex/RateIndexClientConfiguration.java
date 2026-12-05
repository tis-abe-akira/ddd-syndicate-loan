package com.example.syndicateloan.loan.client.rateindex;

import com.example.syndicateloan.loan.domain.RateIndexClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** 金利指標サービスのアダプタを、接続先とタイムアウト(ADR-004)を設定して作る。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RateIndexProperties.class)
class RateIndexClientConfiguration {

    @Bean
    RateIndexClient rateIndexClient(RestClient.Builder builder, RateIndexProperties properties) {
        return new RateIndexRestClient(restClient(builder, properties));
    }

    /** 接続先と、接続・読み取りのタイムアウトを設定した RestClient。 */
    static RestClient restClient(RestClient.Builder builder, RateIndexProperties properties) {
        return builder
                .baseUrl(properties.baseUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(HttpClientSettings.defaults()
                        .withTimeouts(properties.connectTimeout(), properties.readTimeout())))
                .build();
    }
}
