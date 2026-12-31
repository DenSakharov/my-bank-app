package ru.yandex.practicum.accountsservice.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributePrincipalResolver;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class RestClientConfiguration {

    @Bean
    @LoadBalanced
    public RestClient.Builder serviceRestClientBuilder(
            OAuth2AuthorizedClientManager authorizedClientManager
    ) {
        var oauth2Interceptor =
                new OAuth2ClientHttpRequestInterceptor(
                        authorizedClientManager
                );

        oauth2Interceptor.setPrincipalResolver(
                new RequestAttributePrincipalResolver()
        );

        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();

        var requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        return RestClient.builder()
                .requestFactory(requestFactory)
                .requestInterceptor(oauth2Interceptor);
    }
}