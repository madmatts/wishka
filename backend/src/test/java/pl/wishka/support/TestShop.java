package pl.wishka.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;

/**
 * A pretend shop on 127.0.0.1 for integration tests. Host names {@code *.shop.test} resolve to it through the test
 * {@code SafeHttpClient} (see {@link SafeHttpTestConfiguration}); nothing else changes in the SSRF rules.
 */
public final class TestShop {

    private static final TestShop INSTANCE = new TestShop();

    private final HttpServer server;
    private final AtomicInteger productHits = new AtomicInteger();
    private final List<Push> pushes = new CopyOnWriteArrayList<>();

    /** One request the pretend push service got. */
    public record Push(String browser, byte[] body, String authorization, String contentEncoding) {}

    private TestShop() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/product", exchange -> {
            productHits.incrementAndGet();
            html(exchange, 200, """
                    <html><head><title>Kubek ceramiczny | Sklep Testowy</title>
                    <meta property="og:image" content="/photo.png">
                    <script type="application/ld+json">
                    {"@context":"https://schema.org","@type":"Product","name":"Kubek ceramiczny 350 ml",
                     "description":"Ręcznie malowany.","brand":{"@type":"Brand","name":"Kubek"},
                     "offers":{"@type":"Offer","price":"49.90","priceCurrency":"PLN"}}
                    </script></head><body>Kubek</body></html>""");
        });
        server.createContext("/partial", exchange -> html(exchange, 200, """
                <html><head><title>Sweter wełniany - Shop.test</title></head><body></body></html>"""));
        server.createContext("/blocked", exchange -> html(exchange, 403, """
                <html><head><title>shop</title></head><body>
                <script src="https://geo.captcha-delivery.com/x.js"></script></body></html>"""));
        server.createContext("/to-internal", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://10.0.0.1/admin");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/photo.png", exchange -> {
            byte[] png = png();
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, png.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(png);
            }
        });
        // A pretend push service: /push/<status>/<browser> records the request and answers with that status.
        server.createContext("/push/", exchange -> {
            String[] path = exchange.getRequestURI().getPath().split("/");
            pushes.add(new Push(
                    path[3],
                    exchange.getRequestBody().readAllBytes(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Content-Encoding")));
            exchange.sendResponseHeaders(Integer.parseInt(path[2]), -1);
            exchange.close();
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public static TestShop get() {
        return INSTANCE;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public String url(String path) {
        return "http://www.shop.test:" + port() + path;
    }

    public List<Push> pushesTo(String browser) {
        return pushes.stream().filter(push -> push.browser().equals(browser)).toList();
    }

    public int productHits() {
        return productHits.get();
    }

    private static void html(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(Color.PINK);
        g.fillRect(0, 0, 1200, 900);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
