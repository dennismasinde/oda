package io.madden.order;

import io.madden.auth.AdminRole;
import io.madden.auth.AdminAccountRepository;
import io.madden.ShopConfig;
import io.madden.auth.AdminAccount;
import io.madden.auth.Customer;
import io.madden.auth.CustomerRepository;
import io.madden.auth.ShopUser;
import io.madden.cart.CartLine;
import io.madden.cart.PricedCart;
import io.madden.cart.PricingService;
import io.madden.inventory.InventoryService;
import io.madden.inventory.MovementType;
import io.madden.shop.ShopStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I
    private static final SecureRandom RANDOM = new SecureRandom();

    /** What the checkout form collects. Area and address are only used for delivery. */
    public record OrderRequest(FulfilmentType type, String fullName, String phone, String area, String address,
                               String notes, LocalDate dateOfBirth) {}

    private final OrderRepository orders;
    private final PricingService pricing;
    private final DeliveryFeeService fees;
    private final ShopConfig shop;
    private final InventoryService inventory;
    private final ShopStatusService status;
    private final OrderNotifier notifier;
    private final CustomerRepository customers;
    private final AdminAccountRepository adminAccounts;

    public OrderService(OrderRepository orders, PricingService pricing, DeliveryFeeService fees, ShopConfig shop,
                        InventoryService inventory, ShopStatusService status, OrderNotifier notifier,
                        CustomerRepository customers, AdminAccountRepository adminAccounts) {
        this.orders = orders;
        this.pricing = pricing;
        this.fees = fees;
        this.shop = shop;
        this.inventory = inventory;
        this.status = status;
        this.notifier = notifier;
        this.customers = customers;
        this.adminAccounts = adminAccounts;
    }

    /**
     * Creates a PENDING_PAYMENT order. Everything is recomputed here from the database (prices, availability,
     * stock, delivery fee, trading hours, the customer's age and whether they are blocked): nothing from the
     * browser is trusted.
     */
    @Transactional
    public CustomerOrder placeOrder(ShopUser user, List<CartLine> cart, OrderRequest r) {
        ShopStatusService.Status open = status.current();
        if (!open.acceptingOrders()) throw new IllegalStateException(open.message());

        Customer customer = customers.findByGoogleSub(user.googleSub()).orElse(null);
        if (customer != null && customer.isBlocked())
            throw new IllegalStateException("This account can't place orders. Please contact us.");
        if (!AgeCheck.isAtLeast(r.dateOfBirth(), ShopConfig.today(), shop.minAge()))
            throw new IllegalArgumentException("You must be " + shop.minAge() + " or over to order alcohol. Check the date of birth you entered.");

        PricedCart priced = pricing.price(cart);
        if (priced.isEmpty()) throw new IllegalStateException("Your order is empty.");
        if (priced.hasIssues()) throw new IllegalStateException(priced.issues().get(0));

        FulfilmentType type = r.type() == null ? FulfilmentType.DELIVERY : r.type();
        String phone = PhoneNumbers.normalizeKenyan(r.phone());
        String area = clean(r.area());
        String address = clean(r.address());
        if (type == FulfilmentType.DELIVERY) {
            if (area == null || address == null) throw new IllegalArgumentException("Enter your delivery area and address.");
            fees.requireMinimum(priced.subtotal());
        } else {
            area = null;
            address = null;
        }
        long fee = fees.feeFor(type, priced.subtotal());

        CustomerOrder order = new CustomerOrder(newOrderNumber(), user.googleSub(), user.email(),
                isBlank(r.fullName()) ? user.displayName() : r.fullName().trim(),
                type, phone, area, address, clean(r.notes()), r.dateOfBirth(), priced.subtotal(), fee, shop.currency());
        for (PricedCart.PricedLine l : priced.lines()) {
            order.addItem(l.item().getId(), l.item().getName(), l.unitPrice(), l.quantity());
        }
        // Reserve the stock now, so another customer can't take it while this order awaits payment.
        // Any failure rolls the whole transaction back, including reservations already made.
        for (PricedCart.PricedLine l : priced.lines()) {
            if (!inventory.tryRemove(l.item().getId(), l.quantity(), MovementType.ONLINE_RESERVED,
                    order.getOrderNumber(), user.email())) {
                throw new IllegalStateException(l.item().getName() + " has just sold out. Please review your order.");
            }
        }
        if (customer != null) customer.rememberCheckoutDetails(phone, r.dateOfBirth());
        return orders.save(order);
    }

    /** Cancels an order that is still awaiting payment and returns its reserved stock. */
    @Transactional
    public void cancelPending(String orderNumber, String actor) {
        CustomerOrder o = orders.lockByOrderNumber(orderNumber)
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT)
            throw new IllegalStateException("Only orders awaiting payment can be cancelled.");
        o.updateStatus(OrderStatus.CANCELLED);
        for (OrderItem i : o.getItems()) {
            inventory.add(i.getItemId(), i.getQuantity(), MovementType.ONLINE_RELEASED, o.getOrderNumber(), actor, null);
        }
        notifier.cancelled(o);
    }

    /**
     * Moves a paid order one step forward. {@code expected} is the step the screen showed; if someone else
     * already moved the order, this refuses instead of skipping a step. The step that hands the order to
     * the customer (delivered or collected) is refused unless the person confirms they checked the
     * customer's ID, and who did so is recorded on the order.
     */
    @Transactional
    public CustomerOrder advanceFulfilment(AdminAccount actor, String orderNumber, FulfilmentStatus expected, boolean idChecked) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageOrders())
            throw new SecurityException("You are not allowed to update orders.");
        CustomerOrder o = orders.lockByOrderNumber(orderNumber)
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (o.getStatus() != OrderStatus.PAID) throw new IllegalStateException("Only paid orders can be fulfilled.");
        if (o.getFulfilmentStatus() != expected)
            throw new IllegalStateException("This order was just updated by someone else. The board has been refreshed.");
        FulfilmentStatus next = o.getFulfilmentStatus().next(o.getFulfilmentType());
        if (next == null) throw new IllegalStateException("This order is already complete.");
        if (o.getFulfilmentType() == FulfilmentType.DELIVERY
                && (expected == FulfilmentStatus.READY || expected == FulfilmentStatus.DELIVERY_FAILED))
            throw new IllegalStateException("Choose a delivery person to send this order out.");
        if (o.getFulfilmentStatus().handoverNeedsIdCheck(o.getFulfilmentType())) {
            if (!idChecked) throw new IllegalStateException("Confirm that you checked the customer's ID before handing over.");
            o.recordIdCheck(actor.getEmail());
        }
        if (o.getFulfilmentType() == FulfilmentType.DELIVERY && next == FulfilmentStatus.COMPLETED)
            o.recordDelivered(actor.getEmail(), null);
        o.setFulfilmentStatus(next);
        notifier.progress(o, next);
        log.info("FULFILMENT: order={} {} -> {} by {}", orderNumber, expected, next, actor.getEmail());
        return o;
    }

    // ------------------------------------------------------------------ delivery

    /** People an order can be handed to: enabled accounts that may deliver (the owners can cover for a missing rider). */
    @Transactional(readOnly = true)
    public List<AdminAccount> deliveryPeople() {
        return adminAccounts.findAll().stream()
                .filter(a -> a.isEnabled() && a.getRole().canDeliver())
                .sorted(java.util.Comparator.comparing(AdminAccount::getEmail))
                .toList();
    }

    /** Orders still to be delivered by this person, oldest dispatch first. */
    @Transactional(readOnly = true)
    public List<CustomerOrder> activeDeliveries(String email) {
        return orders.findByAssignedToIgnoreCaseAndFulfilmentStatusOrderByDispatchedAtAsc(email, FulfilmentStatus.ON_THE_WAY);
    }

    /** Their latest finished deliveries (delivered or failed). */
    @Transactional(readOnly = true)
    public List<CustomerOrder> recentDeliveries(String email) {
        return orders.findTop30ByAssignedToIgnoreCaseAndFulfilmentStatusInOrderByDeliveryUpdatedAtDesc(
                email, List.of(FulfilmentStatus.COMPLETED, FulfilmentStatus.DELIVERY_FAILED));
    }

    /**
     * Hands a packed order to a delivery person. Also used to send a failed delivery out again or to give one that is
     * already out to someone else. Only order managers and owners may do this.
     */
    @Transactional
    public CustomerOrder dispatch(AdminAccount actor, String orderNumber, String deliveryPersonEmail) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageOrders())
            throw new SecurityException("You are not allowed to send out orders.");
        CustomerOrder o = orders.lockByOrderNumber(orderNumber)
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (o.getStatus() != OrderStatus.PAID) throw new IllegalStateException("Only paid orders can be sent out.");
        if (o.getFulfilmentType() != FulfilmentType.DELIVERY) throw new IllegalStateException("Only delivery orders are sent out; pickups are handed over in the shop.");
        FulfilmentStatus before = o.getFulfilmentStatus();
        if (before != FulfilmentStatus.READY && before != FulfilmentStatus.ON_THE_WAY && before != FulfilmentStatus.DELIVERY_FAILED)
            throw new IllegalStateException("Pack this order before sending it out.");
        AdminAccount rider = adminAccounts.findByEmailIgnoreCase(AdminAccount.normalize(deliveryPersonEmail))
                .filter(AdminAccount::isEnabled)
                .orElseThrow(() -> new IllegalArgumentException("Choose a delivery person."));
        if (!rider.getRole().canDeliver()) throw new IllegalArgumentException(rider.getEmail() + " does not have the delivery role.");
        String previous = o.getAssignedTo();
        o.dispatchTo(rider.getEmail());
        o.setFulfilmentStatus(FulfilmentStatus.ON_THE_WAY);
        notifier.dispatched(o, rider, previous, before != FulfilmentStatus.ON_THE_WAY);
        log.info("DISPATCH: order={} {} -> ON_THE_WAY, rider={} by {}", orderNumber, before, rider.getEmail(), actor.getEmail());
        return o;
    }

    /**
     * Records a successful delivery. The rider must confirm they checked the customer's ID (alcohol), and that is
     * recorded on the order. A delivery person can only do this for orders assigned to them.
     */
    @Transactional
    public CustomerOrder markDelivered(AdminAccount actor, String orderNumber, String note, boolean idChecked) {
        CustomerOrder o = lockPaid(orderNumber);
        requireMayRecordDelivery(actor, o);
        if (!idChecked) throw new IllegalStateException("Confirm that you checked the customer's ID before handing over.");
        o.recordIdCheck(actor.getEmail());
        o.recordDelivered(actor.getEmail(), clean(note));
        o.setFulfilmentStatus(FulfilmentStatus.COMPLETED);
        notifier.progress(o, FulfilmentStatus.COMPLETED);
        log.info("DELIVERED: order={} by {}", orderNumber, actor.getEmail());
        return o;
    }

    /** Records a failed attempt; a reason is required so the shop knows what to do next. */
    @Transactional
    public CustomerOrder markDeliveryFailed(AdminAccount actor, String orderNumber, String reason) {
        if (isBlank(reason)) throw new IllegalArgumentException("Say why the delivery failed.");
        CustomerOrder o = lockPaid(orderNumber);
        requireMayRecordDelivery(actor, o);
        o.recordDeliveryFailed(actor.getEmail(), clean(reason));
        o.setFulfilmentStatus(FulfilmentStatus.DELIVERY_FAILED);
        notifier.deliveryFailed(o, actor.getEmail(), o.getDeliveryNote());
        log.info("DELIVERY FAILED: order={} by {} ({})", orderNumber, actor.getEmail(), o.getDeliveryNote());
        return o;
    }

    private CustomerOrder lockPaid(String orderNumber) {
        CustomerOrder o = orders.lockByOrderNumber(orderNumber)
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (o.getStatus() != OrderStatus.PAID) throw new IllegalStateException("Only paid orders can be delivered.");
        return o;
    }

    /** A delivery person may only act on their own orders; owners and order managers may act on any that are out. */
    private static void requireMayRecordDelivery(AdminAccount actor, CustomerOrder o) {
        if (actor == null || !actor.isEnabled()) throw new SecurityException("Your access has ended.");
        AdminRole r = actor.getRole();
        if (!(r.canDeliver() || r.canManageOrders())) throw new SecurityException("You are not allowed to record deliveries.");
        if (r == AdminRole.DELIVERY && !actor.getEmail().equalsIgnoreCase(o.getAssignedTo()))
            throw new SecurityException("This order is not assigned to you.");
        if (o.getFulfilmentStatus() != FulfilmentStatus.ON_THE_WAY)
            throw new IllegalStateException("This order is not out for delivery.");
    }

    @Transactional(readOnly = true)
    public Optional<CustomerOrder> findForUser(String orderNumber, ShopUser user) {
        return orders.findWithItemsByOrderNumber(orderNumber).filter(o -> o.getCustomerSub().equals(user.googleSub()));
    }

    @Transactional(readOnly = true)
    public Optional<CustomerOrder> findWithItems(String orderNumber) {
        return orders.findWithItemsByOrderNumber(orderNumber);
    }

    @Transactional(readOnly = true)
    public List<CustomerOrder> listForUser(ShopUser user) {
        return orders.findByCustomerSubOrderByCreatedAtDesc(user.googleSub());
    }

    private static String newOrderNumber() {
        StringBuilder sb = new StringBuilder("OD-");
        for (int i = 0; i < 8; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
    private static String clean(String s) { return isBlank(s) ? null : s.trim(); }
}
