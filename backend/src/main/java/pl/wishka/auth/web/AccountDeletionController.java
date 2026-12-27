package pl.wishka.auth.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.auth.application.AccountDeletionService;
import pl.wishka.auth.security.RecentAuthentication;
import pl.wishka.auth.security.SecurityConfig;
import pl.wishka.auth.web.AuthRequests.ReauthenticateRequest;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.security.CurrentUserId;

/**
 * Account deletion: confirm who you are (password here, or a Google login), then delete within 10 minutes. The answer
 * never hints at reservations on the user's items (golden rule 1).
 */
@RestController
@RequestMapping("/api/me")
public class AccountDeletionController {

    private final AccountDeletionService deletion;
    private final RecentAuthentication recentAuthentication;

    public AccountDeletionController(AccountDeletionService deletion, RecentAuthentication recentAuthentication) {
        this.deletion = deletion;
        this.recentAuthentication = recentAuthentication;
    }

    @PostMapping("/reauthenticate")
    public ResponseEntity<Void> reauthenticate(
            @CurrentUserId long userId, @Valid @RequestBody ReauthenticateRequest body, HttpServletRequest request) {
        deletion.checkPassword(userId, body.password());
        recentAuthentication.confirm(request, userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(
            @CurrentUserId long userId,
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (!recentAuthentication.isRecent(request, userId)) {
            throw new ApiException(ErrorCode.REAUTHENTICATION_REQUIRED);
        }
        deletion.delete(userId);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        new CookieClearingLogoutHandler(SecurityConfig.SESSION_COOKIE).logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }
}
