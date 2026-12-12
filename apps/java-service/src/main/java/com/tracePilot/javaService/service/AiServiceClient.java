package com.tracePilot.javaService.service;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final WebClient webClient;
    private final String internalToken;

    public AiServiceClient(
            @Value("${tracepilot.ai-service.base-url}") String baseUrl,
            @Value("${tracepilot.internal-token}") String internalToken
    ) {
        this.webClient = WebClient.builder().baseUrl(baseUrl).build();
        this.internalToken = internalToken;
    }

    public void embedEvent(long eventId){
        webClient.post()
                .uri("/internal/v1/events/{id}/embed", eventId)
                .header("X-Internal-Token", internalToken)
                .retrieve()
                .toBodilessEntity()
                .subscribe(
                        ok -> { },
                        err -> log.warn("embed write-back failed, eventId={}", eventId, err)
                );
    }

    public Flux<ServerSentEvent<String>> diagnoseStream(long eventId){

        return webClient.post()
                .uri("/internal/v1/events/{id}/diagnose/stream", eventId)
                .header("X-Internal-Token", internalToken)
                .retrieve()
                .bodyToFlux(new ParameterizedTypeReference<ServerSentEvent<String>>() {});
    }

    /** 诊断历史：把 ai-service 的 JSON 原样转给前端 */
    public Mono<String> diagnoses(long issueId) {
        return webClient.get()
                .uri("/internal/v1/issues/{id}/diagnoses", issueId)
                .header("X-Internal-Token", internalToken)
                .retrieve()
                .bodyToMono(String.class);
    }


}
