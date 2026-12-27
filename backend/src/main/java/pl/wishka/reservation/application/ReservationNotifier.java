package pl.wishka.reservation.application;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import pl.wishka.common.config.AppProperties;
import pl.wishka.item.api.ItemChanged;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.reservation.domain.Reservation;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/**
 * Notifications about reservations. The only recipient is ever the reserver (golden rule 1): the methods take the
 * reservation, not a recipient. An anonymised reservation (D-25) has nobody to notify.
 */
@Component
class ReservationNotifier {

    private final NotificationPublisher notifications;
    private final UserAccounts users;
    private final Wishlists wishlists;
    private final AppProperties app;
    private final Clock clock;

    ReservationNotifier(
            NotificationPublisher notifications,
            UserAccounts users,
            Wishlists wishlists,
            AppProperties app,
            Clock clock) {
        this.notifications = notifications;
        this.users = users;
        this.wishlists = wishlists;
        this.app = app;
        this.clock = clock;
    }

    void confirmed(Reservation reservation, ItemSnapshot item) {
        send(NotificationType.RESERVATION_CONFIRMED, reservation, item, (params, locale) -> {});
    }

    void cancelled(Reservation reservation, ItemSnapshot item) {
        send(NotificationType.RESERVATION_CANCELLED, reservation, item, (params, locale) -> {});
    }

    void expired(Reservation reservation, ItemSnapshot item) {
        send(NotificationType.RESERVATION_EXPIRED, reservation, item, (params, locale) -> {});
    }

    void dueSoon(Reservation reservation, ItemSnapshot item) {
        LocalDate today = ReservationDates.day(clock.instant());
        // The reminder may be late (the server was down): then the due date is already today.
        boolean dueToday = ReservationDates.day(reservation.getDueAt()).equals(today);
        send(
                NotificationType.RESERVATION_DUE_SOON,
                reservation,
                item,
                (params, locale) -> params.put("dueToday", Boolean.toString(dueToday)));
    }

    void ownerBought(Reservation reservation, ItemSnapshot item) {
        send(NotificationType.RESERVED_ITEM_BOUGHT, reservation, item, (params, locale) -> {});
    }

    void ownerDeleted(Reservation reservation, ItemSnapshot item) {
        send(NotificationType.RESERVED_ITEM_DELETED, reservation, item, (params, locale) -> {});
    }

    /**
     * The owner's account is being deleted. Only the reserver's own reservation is named: neither the owner nor the list,
     * whose name often says who it's for (D-47).
     */
    void ownerGone(Reservation reservation) {
        if (reservation.getUserId() != null) {
            notifications.publish(NotificationEvent.of(
                    NotificationType.RESERVED_LIST_GONE,
                    Recipient.user(reservation.getUserId()),
                    Map.of(
                            NotificationEvent.ITEM_ID,
                            Long.toString(reservation.getItemId()),
                            "itemName",
                            reservation.getItemName(),
                            "actionUrl",
                            myReservationsUrl())));
        }
    }

    void ownerChanged(Reservation reservation, ItemChanged change) {
        ItemSnapshot before = change.before();
        ItemSnapshot after = change.after();
        send(NotificationType.RESERVED_ITEM_CHANGED, reservation, before, (params, locale) -> {
            params.put("newName", before.name().equals(after.name()) ? "" : after.name());
            boolean priceChanged = !Objects.equals(price(before, locale), price(after, locale));
            params.put("priceChanged", Boolean.toString(priceChanged));
            params.put("oldPrice", price(before, locale));
            params.put("newPrice", price(after, locale));
            params.put("linkChanged", Boolean.toString(!Objects.equals(before.url(), after.url())));
            params.put(
                    "descriptionChanged", Boolean.toString(!Objects.equals(before.description(), after.description())));
        });
    }

    /** The asking person agreed to share their name and email; the reserver's stay secret unless they reply (D-7). */
    void asked(Reservation reservation, ItemSnapshot item, UserAccount asker, @Nullable String message) {
        send(
                NotificationType.RESERVATION_CONFLICT_REQUEST,
                reservation,
                item,
                (params, locale) -> {
                    params.put("askerName", asker.displayName());
                    params.put("askerEmail", asker.email());
                    params.put(NotificationEvent.REPLY_TO_EMAIL, asker.email());
                    params.put("message", message == null ? "" : message);
                },
                asker.id());
    }

    private void send(
            NotificationType type,
            Reservation reservation,
            ItemSnapshot item,
            BiConsumer<Map<String, String>, Locale> details,
            Long... alsoNamed) {
        if (reservation.getUserId() == null) {
            return;
        }
        UserAccount reserver = users.findById(reservation.getUserId()).orElse(null);
        if (reserver == null) {
            return;
        }
        Locale locale = reserver.locale();
        Long[] mentions = Stream.concat(Stream.of(item.ownerId()), Stream.of(alsoNamed))
                .distinct()
                .toArray(Long[]::new);
        Map<String, String> params = new HashMap<>();
        params.put(NotificationEvent.ITEM_ID, Long.toString(item.id()));
        params.put("itemName", item.name());
        params.put(
                "ownerName",
                users.findById(item.ownerId()).map(UserAccount::displayName).orElse(""));
        params.put("listName", listName(reservation.getWishlistId()));
        params.put("dueDate", date(reservation.getDueAt(), locale));
        params.put("actionUrl", myReservationsUrl());
        details.accept(params, locale);
        notifications.publish(NotificationEvent.of(type, Recipient.user(reserver.id()), params)
                .mentioning(mentions));
    }

    private String myReservationsUrl() {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .pathSegment("reservations")
                .build()
                .toUriString();
    }

    /** Empty once the list is deleted. */
    private String listName(@Nullable Long wishlistId) {
        return wishlistId == null
                ? ""
                : wishlists.findAllById(List.of(wishlistId)).stream()
                        .map(WishlistInfo::name)
                        .findFirst()
                        .orElse("");
    }

    /** {@code 04.12.2026} in Polish, {@code December 4, 2026} in English. */
    private static String date(Instant instant, Locale locale) {
        String pattern = isEnglish(locale) ? "MMMM d, yyyy" : "dd.MM.yyyy";
        return DateTimeFormatter.ofPattern(pattern, locale)
                .withZone(ReservationDates.ZONE)
                .format(instant);
    }

    /** {@code 199,00 zł} in Polish, {@code PLN 199.00} in English, as in the app; empty without a price. */
    private static String price(ItemSnapshot item, Locale locale) {
        BigDecimal price = item.price();
        if (price == null) {
            return "";
        }
        if (isEnglish(locale)) {
            NumberFormat number = NumberFormat.getNumberInstance(Locale.ENGLISH);
            number.setMinimumFractionDigits(2);
            return item.currency() + " " + number.format(price);
        }
        NumberFormat money = NumberFormat.getCurrencyInstance(Locale.of("pl", "PL"));
        try {
            money.setCurrency(Currency.getInstance(item.currency()));
        } catch (IllegalArgumentException unknownCurrency) {
            return price.toPlainString() + " " + item.currency();
        }
        return money.format(price);
    }

    private static boolean isEnglish(Locale locale) {
        return "en".equals(locale.getLanguage());
    }
}
