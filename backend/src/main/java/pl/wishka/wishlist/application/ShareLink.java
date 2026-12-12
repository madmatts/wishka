package pl.wishka.wishlist.application;

import java.time.Instant;

/** The list's public link as its owner sees it: re-copyable at any time (D-12). */
public record ShareLink(String token, String url, Instant createdAt) {}
