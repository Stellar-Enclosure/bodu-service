package top.egon.cola.tianshi.bodu.infrastructure.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Data
@ConfigurationProperties(prefix = "bodu.zongren")
public class BoduZongrenAuthProperties {

    private String issuer = "https://zongren.stellar.internal";
    private String jwksUri = "http://zongren-service:8080/.well-known/jwks.json";
    private String audience = "stellar-toc";
    private String trustCertPath = "/etc/stellar/trust/ca.crt";
    private Duration clockSkew = Duration.ofSeconds(30);
    private Duration jwksCacheTtl = Duration.ofMinutes(10);
    private Duration jwksRefreshMinInterval = Duration.ofSeconds(5);
}
