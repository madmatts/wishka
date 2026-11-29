package pl.wishka.scraping.extract;

import java.net.URI;
import org.jsoup.nodes.Document;

/**
 * A product page as the shop served it.
 *
 * @param url the URL after redirects; relative links resolve against it ({@code document}'s base URI)
 */
public record FetchedPage(URI url, Document document) {}
