package io.madden.notify;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {

    List<UserNotification> findTop30ByRecipientKeyInOrderByCreatedAtDescIdDesc(Collection<String> keys);

    long countByRecipientKeyInAndReadAtIsNull(Collection<String> keys);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserNotification n set n.readAt = :now where n.recipientKey in :keys and n.readAt is null")
    int markAllRead(@Param("keys") Collection<String> keys, @Param("now") Instant now);

    /** Only touches the row if it belongs to one of the caller's keys. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserNotification n set n.readAt = :now where n.id = :id and n.recipientKey in :keys and n.readAt is null")
    int markRead(@Param("id") Long id, @Param("keys") Collection<String> keys, @Param("now") Instant now);

    @Modifying
    @Query("delete from UserNotification n where n.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
