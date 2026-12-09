package pl.wishka.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pl.wishka.common.security.TurnstileVerifier;

/** Tests never call Cloudflare: the token {@value #FAILING_TOKEN} fails, anything else passes. */
@TestConfiguration(proxyBeanMethods = false)
public class TurnstileTestConfiguration {

    public static final String FAILING_TOKEN = "turnstile-fails";

    @Bean
    @Primary
    TurnstileVerifier testTurnstileVerifier() {
        return (token, clientIp) -> !FAILING_TOKEN.equals(token);
    }
}
