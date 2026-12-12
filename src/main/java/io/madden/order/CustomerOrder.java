package io.madden.order;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shop_orders", indexes = @Index(columnList = "customer_sub"))
public class CustomerOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false, length = 24)
    private String orderNumber;

    @Column(name = "customer_sub", nullable = false, updatable = false, length = 64)
    private String customerSub;
    @Column(nullable = false)
    private String customerEmail;
    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false, length = 16)
    private String contactPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 12)
    private FulfilmentType fulfilmentType;

    /** Delivery only. */
    private String deliveryArea;
    @Column(length = 500)
    private String deliveryAddress;
    /** Gate codes, landmarks, who to ask for... */
    @Column(length = 500)
    private String notes;

    @Column(nullable = false)
    private long subtotal;
    @Column(nullable = false)
    private long deliveryFee;
    @Column(nullable = false)
    private long total;
    @Column(nullable = false, length = 8)
    private String currency;

    /** Payment state. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    /** Fulfilment state; only moves once the order is PAID. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FulfilmentStatus fulfilmentStatus = FulfilmentStatus.NEW;
    private Instant fulfilmentUpdatedAt;

    /** Age confirmation given at checkout (date of birth as typed, checked against the legal age). */
    private LocalDate customerDob;
    private Instant ageConfirmedAt;
    /** Set when staff hand the order over: who checked the customer's ID, and when. */
    private Instant idCheckedAt;
    @Column(length = 320)
    private String idCheckedBy;

    /** Delivery: the rider this order was handed to (email), when, and the latest outcome. All nullable (columns added later). */
    @Column(length = 320)
    private String assignedTo;
    private Instant dispatchedAt;
    private Instant deliveryUpdatedAt;
    @Column(length = 320)
    private String deliveryUpdatedBy;
    /** Free text: who received the goods, or why the delivery failed. */
    @Column(length = 300)
    private String deliveryNote;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
    private Instant paidAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    protected CustomerOrder() {}

    CustomerOrder(String orderNumber, String customerSub, String customerEmail, String customerName,
                  FulfilmentType fulfilmentType, String contactPhone, String deliveryArea, String deliveryAddress,
                  String notes, LocalDate customerDob, long subtotal, long deliveryFee, String currency) {
        this.orderNumber = orderNumber;
        this.customerSub = customerSub;
        this.customerEmail = customerEmail;
        this.customerName = customerName;
        this.fulfilmentType = fulfilmentType;
        this.contactPhone = contactPhone;
        this.deliveryArea = deliveryArea;
        this.deliveryAddress = deliveryAddress;
        this.notes = notes;
        this.customerDob = customerDob;
        this.ageConfirmedAt = Instant.now();
        this.subtotal = subtotal;
        this.deliveryFee = deliveryFee;
        this.total = subtotal + deliveryFee;
        this.currency = currency;
    }

    void addItem(Long itemId, String name, long unitPrice, int qty) {
        items.add(new OrderItem(this, itemId, name, unitPrice, qty));
    }

    public void updateStatus(OrderStatus status) { this.status = status; if (status == OrderStatus.PAID && this.paidAt == null) this.paidAt = Instant.now(); }

    public void markPaid() {
        this.status = OrderStatus.PAID;
        this.paidAt = Instant.now();
    }

    void setFulfilmentStatus(FulfilmentStatus next) {
        this.fulfilmentStatus = next;
        this.fulfilmentUpdatedAt = Instant.now();
    }

    /** Hands the order to a rider (also used to send a failed delivery out again or to reassign it). */
    void dispatchTo(String riderEmail) {
        this.assignedTo = riderEmail;
        this.dispatchedAt = Instant.now();
        this.deliveryNote = null;
    }

    void recordDelivered(String actor, String note) {
        this.deliveryUpdatedAt = Instant.now();
        this.deliveryUpdatedBy = actor;
        this.deliveryNote = note;
    }

    void recordDeliveryFailed(String actor, String reason) {
        this.deliveryUpdatedAt = Instant.now();
        this.deliveryUpdatedBy = actor;
        this.deliveryNote = reason;
    }

    void recordIdCheck(String by) {
        this.idCheckedAt = Instant.now();
        this.idCheckedBy = by;
    }

    public Long getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public String getCustomerSub() { return customerSub; }
    public String getCustomerEmail() { return customerEmail; }
    public String getCustomerName() { return customerName; }
    public String getContactPhone() { return contactPhone; }
    public FulfilmentType getFulfilmentType() { return fulfilmentType; }
    public String getDeliveryArea() { return deliveryArea; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public String getNotes() { return notes; }
    public long getSubtotal() { return subtotal; }
    public long getDeliveryFee() { return deliveryFee; }
    public long getTotal() { return total; }
    public String getCurrency() { return currency; }
    public OrderStatus getStatus() { return status; }
    public FulfilmentStatus getFulfilmentStatus() { return fulfilmentStatus; }
    public Instant getFulfilmentUpdatedAt() { return fulfilmentUpdatedAt; }
    public LocalDate getCustomerDob() { return customerDob; }
    public Instant getAgeConfirmedAt() { return ageConfirmedAt; }
    public Instant getIdCheckedAt() { return idCheckedAt; }
    public String getIdCheckedBy() { return idCheckedBy; }
    public String getAssignedTo() { return assignedTo; }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public Instant getDeliveryUpdatedAt() { return deliveryUpdatedAt; }
    public String getDeliveryUpdatedBy() { return deliveryUpdatedBy; }
    public String getDeliveryNote() { return deliveryNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
    public List<OrderItem> getItems() { return items; }
}
