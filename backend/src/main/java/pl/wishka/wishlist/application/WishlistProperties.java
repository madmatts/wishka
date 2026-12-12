package pl.wishka.wishlist.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param maxListsUnverified lists an account may have before confirming its email address (D-6) */
@ConfigurationProperties(prefix = "app.wishlists")
public record WishlistProperties(int maxListsUnverified) {}
