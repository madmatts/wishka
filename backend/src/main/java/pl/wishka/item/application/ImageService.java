package pl.wishka.item.application;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.http.FetchResponse;
import pl.wishka.common.http.SafeHttpClient;
import pl.wishka.common.http.SafeHttpException;
import pl.wishka.item.domain.ItemImage;
import pl.wishka.item.domain.ItemImageRepository;
import pl.wishka.user.api.AccountDeleting;

/**
 * Item photos: downloaded from the shop through the SSRF-safe client or uploaded by the owner, run through
 * {@link ImageProcessor} and stored as {@code ${IMAGE_STORAGE_PATH}/{uuid}.jpg}. We never hotlink shop images
 * (CLAUDE.md §6). Served without login by their unguessable name (D-9).
 */
@Service
public class ImageService {

    private static final Logger log = LoggerFactory.getLogger(ImageService.class);
    private static final Map<String, String> IMAGE_HEADERS =
            Map.of("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8");

    private final SafeHttpClient http;
    private final ImageProcessor processor;
    private final ItemImageRepository images;
    private final ItemProperties properties;
    private final Path storage;
    private final Clock clock;

    public ImageService(
            SafeHttpClient http,
            ImageProcessor processor,
            ItemImageRepository images,
            ItemProperties properties,
            AppProperties app,
            Clock clock) {
        this.http = http;
        this.processor = processor;
        this.images = images;
        this.properties = properties;
        this.storage = Path.of(app.imageStoragePath()).toAbsolutePath().normalize();
        this.clock = clock;
        try {
            Files.createDirectories(storage);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create image storage " + storage, e);
        }
    }

    /** Downloads and stores a shop photo; empty when it can't be fetched or isn't a usable image. */
    public Optional<UUID> importFromUrl(long ownerId, String imageUrl, @Nullable String referer) {
        try {
            Map<String, String> headers =
                    referer == null ? IMAGE_HEADERS : Map.of("Accept", IMAGE_HEADERS.get("Accept"), "Referer", referer);
            FetchResponse response =
                    http.get(URI.create(imageUrl), properties.imageMaxDownload().toBytes(), headers);
            if (!response.isSuccess()) {
                log.info("Shop photo not downloaded: HTTP {}", response.status());
                return Optional.empty();
            }
            return Optional.of(store(ownerId, response.body(), imageUrl));
        } catch (SafeHttpException | ApiException | IllegalArgumentException e) {
            log.info("Shop photo not used: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Stores a photo the owner uploaded. Throws {@code IMAGE_INVALID} / {@code IMAGE_TOO_LARGE}. */
    public UUID upload(long ownerId, byte[] data) {
        if (data.length > properties.imageMaxUpload().toBytes()) {
            throw new ApiException(
                    ErrorCode.IMAGE_TOO_LARGE,
                    Map.of("maxMb", properties.imageMaxUpload().toMegabytes()));
        }
        return store(ownerId, data, null);
    }

    /** True if the image exists and belongs to {@code ownerId}: items may only use their owner's photos. */
    public boolean isOwnedBy(UUID imageId, long ownerId) {
        return images.findById(imageId).map(i -> i.getOwnerId() == ownerId).orElse(false);
    }

    /** The stored file, if the id is valid. */
    public Optional<Path> file(UUID imageId) {
        Path path = pathOf(imageId);
        return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    public static String publicUrl(UUID imageId) {
        return "/api/images/" + imageId + ".jpg";
    }

    UUID store(long ownerId, byte[] data, @Nullable String sourceUrl) {
        ImageProcessor.ProcessedImage processed = processor.process(data);
        UUID id = UUID.randomUUID();
        Path target = pathOf(id);
        try {
            Path temp = Files.createTempFile(storage, "upload-", ".tmp");
            Files.write(temp, processed.jpeg());
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot store image", e);
        }
        images.save(new ItemImage(
                id,
                ownerId,
                processed.width(),
                processed.height(),
                processed.jpeg().length,
                sourceUrl,
                clock.instant()));
        return id;
    }

    /** Removes photos nobody uses: previews never saved as an item, photos replaced on an item. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    @Transactional
    public int deleteOrphans() {
        var orphans = images.findOrphansCreatedBefore(clock.instant().minus(properties.orphanImageTtl()));
        for (UUID id : orphans) {
            try {
                Files.deleteIfExists(pathOf(id));
            } catch (IOException e) {
                log.warn("Cannot delete orphaned image file {}", id, e);
                continue;
            }
            images.deleteById(id);
        }
        if (!orphans.isEmpty()) {
            log.info("Deleted {} orphaned item images", orphans.size());
        }
        return orphans.size();
    }

    /** The rows go with the account; the files are deleted once that's certain. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onAccountDeleting(AccountDeleting event) {
        List<UUID> ids = images.findIdsByOwnerId(event.userId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (UUID id : ids) {
                    try {
                        Files.deleteIfExists(pathOf(id));
                    } catch (IOException e) {
                        log.error("Photo {} of a deleted account is still on disk, delete it by hand", id, e);
                    }
                }
            }
        });
    }

    private Path pathOf(UUID id) {
        return storage.resolve(id + ".jpg");
    }
}
