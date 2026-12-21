package pl.wishka.user.api;

/**
 * Published (synchronously, in the verifying transaction) when an account's email goes from unconfirmed to confirmed:
 * verification link, password reset or Google linking. Listeners such as circle membership (D-45) run in the same
 * transaction.
 */
public record EmailVerified(long userId) {}
