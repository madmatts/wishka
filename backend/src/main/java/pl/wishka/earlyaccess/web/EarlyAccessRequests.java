package pl.wishka.earlyaccess.web;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Request bodies of the public early-access endpoints. */
public final class EarlyAccessRequests {

    private EarlyAccessRequests() {}

    /**
     * @param consent the "send me an invitation" checkbox; must be ticked
     * @param locale language of the page, used for the emails
     * @param turnstileToken Cloudflare Turnstile response from the widget
     */
    public record SignUpRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @AssertTrue boolean consent,
            @Nullable @Pattern(regexp = "pl|en") String locale,
            @Nullable @Size(max = 2048) String turnstileToken) {}

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {}
}
