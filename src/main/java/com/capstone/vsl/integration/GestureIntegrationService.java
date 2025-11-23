package com.capstone.vsl.integration;

import com.capstone.vsl.integration.dto.GestureInputDTO;
import com.capstone.vsl.integration.dto.NlpResponseDTO;
import com.capstone.vsl.integration.dto.PythonResponseDTO;
import com.capstone.vsl.integration.exception.AiServiceUnavailableException;
import com.capstone.vsl.integration.exception.ExternalServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Gesture Integration Service
 * Handles the hybrid AI pipeline:
 * 1. Client sends JSON Landmarks -> Java forwards to Python Model 1
 * 2. Java sends result to Python Model 2
 * 3. Java returns Final Text
 * 
 * Features:
 * - Robust error handling with timeouts
 * - Comprehensive logging
 * - Fallback mechanism (returns raw text if Model 2 fails)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GestureIntegrationService {

    @Qualifier("gestureRestClient")
    private final RestClient gestureRestClient;

    @Qualifier("nlpRestClient")
    private final RestClient nlpRestClient;

    /**
     * Process gesture input through the AI pipeline
     * 
     * Pipeline:
     * 1. Validate input
     * 2. Call Model 1 (Gesture Recognition) -> Get raw text
     * 3. Call Model 2 (NLP/Accent Correction) -> Get corrected Vietnamese text
     * 4. Return final result (with fallback to raw text if Model 2 fails)
     *
     * @param input Gesture input with landmarks
     * @return Final corrected Vietnamese text
     * @throws IllegalArgumentException if input is invalid
     * @throws AiServiceUnavailableException if AI service is offline
     * @throws ExternalServiceException if external service returns error
     */
    public String processGesture(GestureInputDTO input) {
        // Validation
        if (input.frames() == null || input.frames().isEmpty()) {
            throw new IllegalArgumentException("Frames cannot be empty");
        }

        var frameCount = input.frames().size();
        log.info("Received gesture request with [{}] frames", frameCount);

        // Step 1: Call Model 1 (Gesture Recognition -> Raw Text)
        var rawText = callGestureModel(input);
        log.info("Model 1 (Gesture Recognition) returned: '{}'", rawText);

        // Step 2: Call Model 2 (NLP/Accent Correction -> Vietnamese Text)
        try {
            var correctedText = callNlpModel(rawText);
            log.info("Model 2 (NLP) returned: '{}'", correctedText);
            return correctedText;
        } catch (AiServiceUnavailableException | ExternalServiceException e) {
            // Fallback: Return raw text if Model 2 fails (better something than nothing)
            log.warn("Model 2 failed, returning raw text from Model 1 as fallback. Error: {}", e.getMessage());
            return rawText;
        }
    }

    /**
     * Call Model 1: Gesture Recognition
     * POST to gesture-url with gesture input
     * Returns raw text without accents (e.g., "truonghoc")
     *
     * @param input Gesture input with landmarks
     * @return Raw text from gesture recognition
     * @throws AiServiceUnavailableException if service is offline
     * @throws ExternalServiceException if service returns error
     */
    private String callGestureModel(GestureInputDTO input) {
        try {
            log.debug("Calling Gesture Recognition Model with {} frames", input.frames().size());

            ResponseEntity<PythonResponseDTO> response = gestureRestClient.post()
                    .uri("")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(input)
                    .retrieve()
                    .toEntity(PythonResponseDTO.class);

            var responseBody = response.getBody();
            if (responseBody == null || responseBody.result() == null || responseBody.result().trim().isEmpty()) {
                throw new ExternalServiceException("Gesture Recognition Model returned empty response", 
                        HttpStatus.INTERNAL_SERVER_ERROR.value());
            }

            log.debug("Gesture Recognition response: result='{}', confidence={}", 
                    responseBody.result(), responseBody.confidence());

            return responseBody.result().trim();

        } catch (ResourceAccessException e) {
            log.error("Gesture Recognition Model is unavailable: {}", e.getMessage());
            throw new AiServiceUnavailableException("AI Service (Gesture Recognition) is offline", e);
        } catch (HttpServerErrorException e) {
            log.error("Gesture Recognition Model returned server error: {} - {}", 
                    e.getStatusCode(), e.getMessage());
            throw new ExternalServiceException(
                    "Gesture Recognition Model error: " + e.getStatusCode(), 
                    e.getStatusCode().value(), 
                    e);
        } catch (Exception e) {
            log.error("Failed to call Gesture Recognition Model: {}", e.getMessage(), e);
            throw new ExternalServiceException(
                    "Failed to process gesture recognition: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    e);
        }
    }

    /**
     * Call Model 2: NLP/Accent Correction
     * POST to nlp-url with raw text
     * Returns corrected Vietnamese text with accents (e.g., "trường học")
     *
     * @param rawText Raw text without accents from Model 1
     * @return Corrected Vietnamese text with accents
     * @throws AiServiceUnavailableException if service is offline
     * @throws ExternalServiceException if service returns error
     */
    private String callNlpModel(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            throw new IllegalArgumentException("Raw text cannot be empty");
        }

        try {
            log.debug("Calling NLP Model with text: '{}'", rawText);

            // Prepare request body: {"text": "truonghoc"}
            var requestBody = Map.of("text", rawText);

            ResponseEntity<NlpResponseDTO> response = nlpRestClient.post()
                    .uri("")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .toEntity(NlpResponseDTO.class);

            var responseBody = response.getBody();
            if (responseBody == null || responseBody.text() == null || responseBody.text().trim().isEmpty()) {
                throw new ExternalServiceException("NLP Model returned empty response", 
                        HttpStatus.INTERNAL_SERVER_ERROR.value());
            }

            log.debug("NLP Model response: '{}'", responseBody.text());
            return responseBody.text().trim();

        } catch (ResourceAccessException e) {
            log.error("NLP Model is unavailable: {}", e.getMessage());
            throw new AiServiceUnavailableException("AI Service (NLP) is offline", e);
        } catch (HttpServerErrorException e) {
            log.error("NLP Model returned server error: {} - {}", e.getStatusCode(), e.getMessage());
            throw new ExternalServiceException(
                    "NLP Model error: " + e.getStatusCode(), 
                    e.getStatusCode().value(), 
                    e);
        } catch (Exception e) {
            log.error("Failed to call NLP Model: {}", e.getMessage(), e);
            throw new ExternalServiceException(
                    "Failed to process NLP correction: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    e);
        }
    }
}

