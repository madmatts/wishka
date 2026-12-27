package pl.wishka.notification.application;

/** A way to deliver notifications (email, in-app, push). Implementations must throw on failure so it's retried. */
public interface NotificationChannel {

    Channel channel();

    /** Whether this channel can reach the recipient at all; preferences are checked separately. */
    boolean supports(DeliveryTarget target);

    void deliver(DeliveryTarget target);
}
