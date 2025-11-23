package com.capstone.vsl.integration.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * AI Service Configuration
 * Configures RestClient with proper timeouts to prevent the application from hanging
 */
@Configuration
public class AiServiceConfig {

    @Value("${ai.service.gesture-url:http://localhost:5000/predict}")
    private String gestureUrl;

    @Value("${ai.service.nlp-url:http://localhost:5001/add-accents}")
    private String nlpUrl;

    @Value("${ai.service.timeout:5000}")
    private int timeoutMs;

    /**
     * Creates a request factory with configured timeouts
     * Connect Timeout: Time to establish connection
     * Read Timeout: Time to wait for response
     * 
     * @return Configured ClientHttpRequestFactory
     */
    @Bean
    public SimpleClientHttpRequestFactory aiRequestFactory() {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));
        return requestFactory;
    }

    /**
     * Creates RestClient for Gesture Recognition Model (Model 1)
     */
    @Bean("gestureRestClient")
    public RestClient gestureRestClient(SimpleClientHttpRequestFactory requestFactory) {
        return RestClient.builder()
                .baseUrl(gestureUrl)
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Creates RestClient for NLP/Accent Correction Model (Model 2)
     */
    @Bean("nlpRestClient")
    public RestClient nlpRestClient(SimpleClientHttpRequestFactory requestFactory) {
        return RestClient.builder()
                .baseUrl(nlpUrl)
                .requestFactory(requestFactory)
                .build();
    }
}

