package pl.wishka.scraping.api;

/** What reading a product page gave us. The user always ends up on the editable form (CLAUDE.md §6). */
public record ScrapeResult(Outcome outcome, ScrapedProduct product) {

    public enum Outcome {
        /** Name, price and photo found. */
        FOUND,
        /** The page loaded and some data was found. */
        PARTIAL,
        /** The page loaded but held nothing we could use. */
        NOT_FOUND,
        /** The shop refuses automated reading (bot protection), see docs/scraper-report.md. */
        BLOCKED,
        /** Timeout, network error, server error or a missing page. */
        UNAVAILABLE
    }

    public static ScrapeResult of(Outcome outcome) {
        return new ScrapeResult(outcome, ScrapedProduct.EMPTY);
    }

    public static ScrapeResult of(ScrapedProduct product) {
        Outcome outcome =
                product.isComplete() ? Outcome.FOUND : product.isEmpty() ? Outcome.NOT_FOUND : Outcome.PARTIAL;
        return new ScrapeResult(outcome, product);
    }
}
