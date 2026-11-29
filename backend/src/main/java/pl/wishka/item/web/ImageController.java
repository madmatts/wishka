package pl.wishka.item.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.ratelimit.IpRateLimiter;
import pl.wishka.common.ratelimit.RateLimit;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.item.application.ImageService;

/** Upload of own photos, and serving of stored photos by their unguessable name (D-9). */
@RestController
public class ImageController {

    private static final RateLimit UPLOADS = new RateLimit("image-upload", 30, Duration.ofMinutes(10));

    private final ImageService images;
    private final IpRateLimiter limiter;

    public ImageController(ImageService images, IpRateLimiter limiter) {
        this.images = images;
        this.limiter = limiter;
    }

    public record UploadedImage(UUID id, String url) {}

    @PostMapping("/api/me/images")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadedImage upload(@CurrentUserId long userId, @RequestParam("file") MultipartFile file) {
        if (!limiter.tryConsume(UPLOADS, "user:" + userId)) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        try {
            UUID id = images.upload(userId, file.getBytes());
            return new UploadedImage(id, ImageService.publicUrl(id));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Public: the random UUID is the access control. Files never change (a new photo gets a new id), so browsers may
     * cache them forever.
     */
    @GetMapping("/api/images/{name:[0-9a-fA-F-]{36}}.jpg")
    public ResponseEntity<Resource> serve(@PathVariable String name) {
        UUID id;
        try {
            id = UUID.fromString(name);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return images.file(id)
                .<ResponseEntity<Resource>>map(path -> ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_JPEG)
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365))
                                .cachePublic()
                                .immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(new FileSystemResource(path)))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }
}
