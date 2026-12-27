package pl.wishka.sharing.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.Circles;
import pl.wishka.item.api.GiftItem;
import pl.wishka.item.api.GiftItems;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.sharing.domain.ListShare;
import pl.wishka.sharing.domain.ListShareRepository;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.WishlistItemsAdded;
import pl.wishka.wishlist.api.Wishlists;

/**
 * "Ania added 2 items to her list" for the members of the circles that see it. One notification per list, sent once
 * nothing was added for {@link #QUIET} (D-22). Who sees the list and what is still on it is decided when it's sent, so
 * nobody hears about items that were taken off again or lists no longer shared with them.
 */
@Service
public class ListAdditionsService {

    static final Duration QUIET = Duration.ofMinutes(15);

    /** Names listed in the email; the rest is a number. */
    private static final int NAMED_ITEMS = 5;

    private final JdbcTemplate jdbc;
    private final ListShareRepository shares;
    private final Wishlists wishlists;
    private final GiftItems items;
    private final Circles circles;
    private final UserAccounts users;
    private final NotificationPublisher notifications;
    private final SharedListLinks links;
    private final Clock clock;

    public ListAdditionsService(
            JdbcTemplate jdbc,
            ListShareRepository shares,
            Wishlists wishlists,
            GiftItems items,
            Circles circles,
            UserAccounts users,
            NotificationPublisher notifications,
            SharedListLinks links,
            Clock clock) {
        this.jdbc = jdbc;
        this.shares = shares;
        this.wishlists = wishlists;
        this.items = items;
        this.circles = circles;
        this.users = users;
        this.notifications = notifications;
        this.links = links;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onItemsAdded(WishlistItemsAdded event) {
        Timestamp now = Timestamp.from(clock.instant());
        for (Long itemId : event.itemIds()) {
            jdbc.update("""
                    insert into shared_list_additions (wishlist_id, item_id, added_at) values (?, ?, ?)
                    on conflict (wishlist_id, item_id) do update set added_at = excluded.added_at
                    """, event.wishlistId(), itemId, now);
        }
    }

    /** Whoever sees the list for the first time sees everything on it: earlier additions are no news. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void forget(long wishlistId) {
        jdbc.update("delete from shared_list_additions where wishlist_id = ?", wishlistId);
    }

    /** Lists whose owner has stopped adding. */
    @Transactional(readOnly = true)
    public List<Long> settled() {
        return jdbc.queryForList(
                "select wishlist_id from shared_list_additions group by wishlist_id having max(added_at) <= ?",
                Long.class,
                Timestamp.from(clock.instant().minus(QUIET)));
    }

    /** Tells the members about one list, in one transaction with forgetting the additions. */
    @Transactional
    public void announce(long wishlistId) {
        Set<Long> added = new HashSet<>(jdbc.queryForList(
                "delete from shared_list_additions where wishlist_id = ? returning item_id", Long.class, wishlistId));
        WishlistInfo list = wishlists.findById(wishlistId).orElse(null);
        if (list == null || added.isEmpty()) {
            return;
        }
        List<GiftItem> visible =
                items.findActive(list.itemIds().stream().filter(added::contains).toList());
        Set<Long> circleIds = shares.findByWishlistId(wishlistId).stream()
                .map(ListShare::getCircleId)
                .collect(Collectors.toSet());
        if (visible.isEmpty() || circleIds.isEmpty()) {
            return;
        }
        String ownerName =
                users.findById(list.ownerId()).map(UserAccount::displayName).orElse("");
        Map<String, String> params = Map.of(
                "ownerName", ownerName,
                "listName", list.name(),
                "count", Integer.toString(visible.size()),
                "itemNames",
                        visible.stream().limit(NAMED_ITEMS).map(GiftItem::name).collect(Collectors.joining(", ")),
                "moreCount", Integer.toString(Math.max(0, visible.size() - NAMED_ITEMS)),
                "actionUrl", links.list(wishlistId));
        circles.membersOf(circleIds).stream()
                .filter(memberId -> memberId != list.ownerId())
                .forEach(memberId -> notifications.publish(
                        NotificationEvent.of(NotificationType.SHARED_LIST_ITEM_ADDED, Recipient.user(memberId), params)
                                .mentioning(list.ownerId())));
    }
}
