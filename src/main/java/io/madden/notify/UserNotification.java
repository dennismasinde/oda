package io.madden.notify;

import jakarta.persistence.*;

import java.time.Instant;

/** One in-app notification for one recipient (see {@link NotificationService} for how recipients are keyed). */
@Entity
@Table(name = "user_notifications", indexes = @Index(columnList = "recipient_key, created_at"))
public class UserNotification {

    public enum Type {
        PAYMENT_RECEIVED, PAYMENT_FAILED,
        ORDER_PACKING, ORDER_READY, ORDER_ON_THE_WAY, ORDER_COMPLETED, ORDER_CANCELLED,
        DELIVERY_ASSIGNED, DELIVERY_FAILED,
        NEW_ORDER, LOW_STOCK
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_key", nullable = false, updatable = false, length = 340)
    private String recipientKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24)
    private Type type;

    @Column(nullable = false, updatable = false, length = 120)
    private String title;

    @Column(nullable = false, updatable = false, length = 400)
    private String message;

    /** App route to open when clicked, e.g. "order/OD-ABC123" or "admin?section=Orders". */
    @Column(updatable = false, length = 200)
    private String link;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant readAt;

    protected UserNotification() {}

    UserNotification(String recipientKey, Type type, String title, String message, String link) {
        this.recipientKey = recipientKey;
        this.type = type;
        this.title = title.length() > 120 ? title.substring(0, 120) : title;
        this.message = message.length() > 400 ? message.substring(0, 400) : message;
        this.link = link;
    }

    public Long getId() { return id; }
    public String getRecipientKey() { return recipientKey; }
    public Type getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getLink() { return link; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
