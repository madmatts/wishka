package pl.wishka.scraping.api;

import java.net.URI;

/** Reads product data from a shop page. The scraping module's API for other modules. */
public interface ProductScraper {

    /**
     * Fetches {@code url} through the SSRF-safe client and extracts what it can.
     *
     * @throws pl.wishka.common.error.ApiException {@code URL_NOT_ALLOWED} for URLs we refuse to open (scheme, port,
     *     private or local addresses, also after a redirect)
     */
    ScrapeResult scrape(URI url);
}
