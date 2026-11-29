package pl.wishka.common.http;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SafeHttpConfig {

    @Bean(destroyMethod = "close")
    SafeHttpClient safeHttpClient(SafeHttpProperties properties, Clock clock) {
        return new SafeHttpClient(properties, clock);
    }
}
