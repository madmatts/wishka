package pl.wishka.item.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * @param maxItemsUnverified items an account may have before confirming its email address (D-6)
 * @param imageMaxSide stored photos are scaled down to fit this square (px)
 * @param imageMaxDownload shop photos bigger than this are skipped
 * @param imageMaxUpload own photos bigger than this are refused ({@code IMAGE_TOO_LARGE})
 * @param imageMaxPixels decompression-bomb guard: images claiming more pixels are refused before decoding
 * @param orphanImageTtl a photo no item uses is deleted after this (abandoned previews, replaced photos)
 */
@ConfigurationProperties(prefix = "app.items")
public record ItemProperties(
        int maxItemsUnverified,
        int imageMaxSide,
        DataSize imageMaxDownload,
        DataSize imageMaxUpload,
        long imageMaxPixels,
        Duration orphanImageTtl) {}
