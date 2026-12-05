# Scraper report (Phase 2a spike)

**Date:** 2026-11-29 · **From:** the author's dev machine (home connection, residential IP) · **Client:** the real
`SafeHttpClient` (Java 25 TLS, Apache HttpClient 5, SSRF checks on, 8 s budget for the spike) · **Harness:**
`backend/src/test/java/pl/wishka/scraping/ScrapingSpike.java` (tag `spike`, never runs in CI).

Re-run: `cd backend && ./mvnw test -Dtest=ScrapingSpike -Dtest.excludedGroups=none [-Dspike.shops=amazon,x-kom]`.
Raw output lands in `backend/target/spike/report.md` with every fetched page next to it.

## What was tested

- 4 URLs per shop (Amazon 7): real product pages; for the shops that blocked everything, also the homepage, a category
  page and a search page, to make sure the block is site-wide and not a dead link.
- Each URL with **three request identities**, 4 s apart:

| profile | User-Agent | other headers |
|---|---|---|
| `bot` | `WishkaBot/0.1 (+https://wishka.pl)` (honest) | `Accept: text/html`, `Accept-Language: pl-PL` |
| `chrome` | desktop Chrome 142 | `Accept`, `Accept-Language` |
| `browser` | desktop Chrome 142 | full browser set incl. `Sec-Fetch-*`, `Upgrade-Insecure-Requests` |

- For every page that loaded: JSON-LD `schema.org/Product`, OpenGraph (`og:*`, `product:price:*`), microdata
  `itemprop=price`, `<title>`, and a download of the product image through the same client.

## Results per shop

| Shop | `bot` | `chrome` / `browser` | Name | Price | Image | Data source | Verdict |
|---|---|---|---|---|---|---|---|
| **x-kom** | ✅ 200 (4/4) | ❌ 403 Cloudflare "Attention Required" (8/8) | ✅ | ✅ PLN | ✅ webp | JSON-LD + OG `product:price:*` | **generic** + tiny fix (image URL) |
| **Rossmann** | ✅ 200 (4/4) | ✅ 200 (8/8) | ⚠️ without brand | ✅ PLN | ✅ webp | JSON-LD + OG `product:price:amount` | **generic** (+ brand rule) |
| **Media Expert** | ✅ 200 (4/4) | ❌ 403 JS challenge "potwierdź, że nie jesteś robotem" (8/8) | ✅ | ✅ PLN | ✅ (use `og:image`) | JSON-LD + OG | **generic** |
| **Komputronik** | ⚠️ 200 on the first request, then 429 | same | ✅ | ✅ PLN | ✅ webp | JSON-LD (OG has no price) | **generic, best effort** |
| **Amazon.pl** | ✅ 200 (7/7) | ⚠️ 200 but captcha on 3/4 in run 1; 200 in run 2 | ✅ | ✅ (from HTML) | ✅ (from HTML) | JSON-LD has the **name only**; OG generic | **per-shop extractor** |
| **Allegro** | ❌ 403 DataDome (and a timeout on the homepage) | ❌ 403 DataDome (all) | – | – | – | nothing | **not supported → manual entry** (D-11) |

Timings: 30–2 000 ms per page (Amazon ~1.5 s, everything else mostly < 600 ms). Pages are 0.3–1.4 MB of HTML, so the
planned 2 MB HTML limit fits all of them.

## Findings

1. **The honest bot identity works best.** A Java client that claims to be Chrome is caught by Cloudflare at x-kom and
   Media Expert, and gets captchas at Amazon. The likely reason is that its TLS fingerprint doesn't match what it claims
   (`curl` with the same Chrome User-Agent passes x-kom). Saying "I'm WishkaBot" gets real pages from x-kom, Media
   Expert, Rossmann and Amazon, and Amazon even adds a JSON-LD block for it. Pretending to be a browser is both worse
   and less honest.
2. **The generic extractor (JSON-LD → OpenGraph → `<title>`) covers x-kom, Rossmann, Media Expert and Komputronik.**
   It needs four small rules:
   - **Image:** prefer `og:image`. JSON-LD gives a 150×150 thumbnail at Media Expert and the "medium" size at Rossmann,
     while OG has the large one. Fall back to the JSON-LD image.
   - **Name:** prefer the JSON-LD `name`. OG titles carry shop slogans ("… - najlepsze ceny, tysiące opinii w
     x-kom.pl"). If the JSON-LD `brand` isn't in the name, put it in front. Rossmann's name is
     "woda perfumowana dla kobiet, 50 ml" with brand "Banderas".
   - **HTML entities** in JSON-LD strings must be decoded. Amazon sends `&mdash;` and `&lstrok;` inside JSON.
   - **Prices:** JSON-LD/OG give `1399`, `1099.00`, `149.99` (dot decimals). HTML prices look like
     `3 615,10zł` with a non-breaking space. The price parser must handle both forms.
3. **x-kom image URLs contain a `{SEO}` placeholder** (`…/product-new-big,{SEO},2023/10/pr_….jpg`). Replacing it with
   any slug downloads the image; left as-is, the CDN answers 403. This calls for a small `XKomExtractor` that wraps the
   generic one.
4. **Amazon needs its own extractor.** JSON-LD has only `name`, and `og:title`/`og:image` are the generic "Amazon"
   logo. The HTML has everything:
   - name from `#productTitle`;
   - price from `.a-offscreen` inside `#corePrice_feature_div` / `#corePriceDisplay_desktop_feature_div`;
   - full-size image from `img[data-old-hires]` (`…_AC_SL1500_.jpg`).

   For products that are **currently unavailable** (3 of the 7 sampled) there is no buy-box price at all. Every other
   price on the page belongs to recommended products, so the extractor must read the price only inside the core price
   block, never "the first price on the page". Those items get name and image, without a price.
5. **Komputronik rate-limits by IP.** The first request returned the full page with complete JSON-LD (name, price 369
   PLN, image, brand, availability). From the second request on, every profile got Cloudflare **429 "Just a moment"**.
   That was still true 20 minutes later; my earlier manual probing probably contributed. A user who pastes one link now
   and then will usually get data. When they don't, we show "fill in manually".
6. **Allegro blocks everything with DataDome:** offers, categories, the homepage, every identity. Without a headless
   browser and a lot of evasion (which we won't do) or the official Allegro REST API (D-11: not in MVP), Allegro is
   **manual entry**. The block page is recognisable (403 + `captcha-delivery.com`), so we can show a specific message.
7. **No shop needs a headless browser** beyond what the per-shop rules above cover, so **no ADR and no extra container**.
8. **Images download fine** through `SafeHttpClient` from every supported shop's CDN: webp (x-kom, Rossmann,
   Komputronik), jpeg (Amazon, Media Expert), 3–330 KB. The pipeline must handle webp as input.

## Recommendations for step 2b

| # | Recommendation |
|---|---|
| R1 | Default outbound `User-Agent` = `WishkaBot/0.1 (+https://wishka.pl)`, still overridable with `HTTP_USER_AGENT`. No browser imitation. |
| R2 | Extractors: `GenericExtractor` with the rules from finding 2 · `XKomExtractor` (generic + `{SEO}` fix) · `AmazonExtractor` (HTML selectors, core price block only). No Allegro/Komputronik/Media Expert/Rossmann classes. |
| R3 | **Blocked-response detection** → error code `SCRAPE_BLOCKED` ("this shop doesn't let us read the page automatically, fill in the details yourself"), separate from `SCRAPE_FAILED` (we got the page but found nothing) and `SCRAPE_TIMEOUT`. Signals: 403/429/503 + DataDome / Cloudflare interstitial / "Enable JavaScript and cookies" / Amazon captcha. The user always lands on the editable form with the URL already filled in. |
| R4 | **Allegro short-circuit:** `allegro.pl` is known to be blocked, so we skip the fetch and show the manual form right away with a friendly notice. |
| R5 | Be polite and avoid being rate-limited: at most **1 request per host every ~3 s** across all users (in memory, D-10 style), plus a **1 h in-memory cache** of preview results by URL. The per-user preview limit from the plan stays. |
| R6 | Partial data is normal (Amazon unavailable products have no price). The preview shows what was found and marks the rest as "fill in". |

## Risks and open points

- **Update 2026-11-29 (step 2b acceptance run):** Media Expert started answering 403 to the bot identity as well, even
  from `curl`, after the repeated spike runs from this IP. So, like Komputronik, it is best effort per IP. The
  app shows "This shop doesn't allow automatic reading" and keeps the link. x-kom, Rossmann and Amazon still filled
  name, price and photo in the same run.

- **Production runs from a VPS (datacenter IP).** Bot protection is usually stricter there than on a home connection,
  so the green rows above may turn yellow in production. The spike stays in the repo, so it can be **re-run from the VPS
  in Phase 8** to confirm. The UX doesn't change either way, because blocked always means "fill in manually".
- **Shops change their HTML.** The generic path depends only on standards (JSON-LD/OG). The Amazon selectors are
  the fragile part, covered by fixture tests, and when they break the result is "fill in manually", not an error page.
- **Legal/ToS:** reading one product page when a user pastes its link, with an honest User-Agent, is the same thing
  link-preview bots (Slack, Messenger) do. It stays an open point to review before the public launch (already in the
  plan).
- **Fixtures** for extractor tests are stored trimmed (styles and non-JSON-LD scripts removed) in
  `backend/src/test/resources/scraping/`. The Komputronik product page still has to be captured again once its rate
  limit clears; its JSON-LD fields are recorded above.

## Appendix: raw results (run 1, all shops × three profiles)

| shop | # | profile | status | KB | blocking | JSON-LD Product | OG price | image |
|---|---|---|---|---|---|---|---|---|
| allegro | 1–3 | all | 403 | 0 | DataDome | – | – | – |
| allegro | 4 (home) | bot / others | timeout / 403 | 0 | DataDome | – | – | – |
| amazon | 1–4 | bot | 200 | 640–900 | – | name only | – | generic logo |
| amazon | 1–4 | chrome, browser | 200 | 1 230–1 540 | – | – | – | – |
| amazon (run 2) | 5–7 | bot | 200 | 720–1 030 | – | name only | – | HTML `data-old-hires` ✅ |
| x-kom | 1–4 | bot | 200 | 1 010–1 260 | – | ✅ | ✅ | 200 webp 11–22 KB |
| x-kom | 1–4 | chrome, browser | 403 | 5 | Cloudflare | – | – | – |
| komputronik | 1 | bot, chrome | 200 | 1 360 | – | ✅ | – | 200 webp 14 KB |
| komputronik | 1 (browser), 2–4 | all | 429 | 5 | Cloudflare | – | – | – |
| mediaexpert | 1 | bot | 200 | 1 080 | – | ✅ | ✅ | 200 jpeg |
| mediaexpert | 2–4 (category/search/home) | bot | 200 | 570–900 | – | – | – | – |
| mediaexpert | 1–4 | chrome, browser | 403 | 524 | JS challenge | – | – | – |
| rossmann | 1–4 | all | 200 | 290–470 | – | ✅ | ✅ | 200 webp 27–71 KB |
