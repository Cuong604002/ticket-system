package com.ticket.system.classification.ai.config;

import com.ticket.system.classification.ai.client.AiClassificationClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(AiServiceProperties.class)
public class AiServiceConfiguration {

    @Bean
    RestClient aiServiceRestClient(
            AiServiceProperties properties) {

        if (properties.getConnectTimeout().isZero()
                || properties.getConnectTimeout().isNegative()
                || properties.getReadTimeout().isZero()
                || properties.getReadTimeout().isNegative()) {
            throw new IllegalArgumentException("AI Service timeouts must be positive.");
        }

        SimpleClientHttpRequestFactory requestFactory =
                new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeout());
        requestFactory.setReadTimeout(properties.getReadTimeout());

        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    AiClassificationClient aiClassificationClient(
            RestClient aiServiceRestClient,
            ObjectMapper objectMapper) {
        return new AiClassificationClient(aiServiceRestClient, objectMapper);
    }
}
