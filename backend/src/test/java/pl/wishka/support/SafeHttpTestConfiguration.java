package pl.wishka.support;

import java.net.InetAddress;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pl.wishka.common.http.AddressPolicy;
import pl.wishka.common.http.SafeHttpClient;
import pl.wishka.common.http.SafeHttpProperties;

/**
 * Integration tests reach the {@link TestShop} on 127.0.0.1 under {@code *.shop.test}: loopback counts as public here
 * and the shop's port joins 80/443. Private, link-local and metadata addresses and every other port stay blocked, so
 * the SSRF behaviour of the real client is still what the tests see.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SafeHttpTestConfiguration {

    @Bean(destroyMethod = "close")
    @Primary
    SafeHttpClient testSafeHttpClient(SafeHttpProperties properties, Clock clock) {
        TestShop shop = TestShop.get();
        Set<Integer> ports = new HashSet<>(properties.allowedPorts());
        ports.add(shop.port());
        SafeHttpProperties withShopPort = new SafeHttpProperties(
                properties.userAgent(),
                properties.totalTimeout(),
                properties.connectTimeout(),
                properties.maxRedirects(),
                ports);
        InetAddress loopback = InetAddress.getLoopbackAddress();
        return new SafeHttpClient(
                withShopPort,
                host -> host.endsWith(".shop.test") ? new InetAddress[] {loopback} : InetAddress.getAllByName(host),
                address -> address.equals(loopback) || AddressPolicy.isPublic(address),
                clock);
    }
}
