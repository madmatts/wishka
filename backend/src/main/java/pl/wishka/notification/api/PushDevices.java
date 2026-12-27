package pl.wishka.notification.api;

/** The browsers that get a user's push notifications. */
public interface PushDevices {

    /**
     * Stops push on all of them, for "log out everywhere": a lost phone must not keep showing who asks about which
     * gift. A browser where the user is still logged in, or logs in again, registers itself anew when the app opens.
     */
    void forgetAll(long userId);
}
