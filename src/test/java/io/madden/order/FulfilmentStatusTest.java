package io.madden.order;

import org.junit.jupiter.api.Test;

import static io.madden.order.FulfilmentStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class FulfilmentStatusTest {

    @Test
    void deliveryGoesThroughOnTheWay() {
        assertEquals(PACKING, NEW.next(FulfilmentType.DELIVERY));
        assertEquals(READY, PACKING.next(FulfilmentType.DELIVERY));
        assertEquals(ON_THE_WAY, READY.next(FulfilmentType.DELIVERY));
        assertEquals(COMPLETED, ON_THE_WAY.next(FulfilmentType.DELIVERY));
        assertNull(COMPLETED.next(FulfilmentType.DELIVERY));
    }

    @Test
    void pickupSkipsOnTheWay() {
        assertEquals(COMPLETED, READY.next(FulfilmentType.PICKUP));
        assertEquals(java.util.List.of(NEW, PACKING, READY, COMPLETED), steps(FulfilmentType.PICKUP));
    }

    @Test
    void idCheckIsNeededOnlyOnTheStepThatHandsOverTheOrder() {
        assertFalse(NEW.handoverNeedsIdCheck(FulfilmentType.DELIVERY));
        assertFalse(PACKING.handoverNeedsIdCheck(FulfilmentType.DELIVERY));
        assertFalse(READY.handoverNeedsIdCheck(FulfilmentType.DELIVERY));   // READY -> ON_THE_WAY: still in our hands
        assertTrue(ON_THE_WAY.handoverNeedsIdCheck(FulfilmentType.DELIVERY));
        assertTrue(READY.handoverNeedsIdCheck(FulfilmentType.PICKUP));
        assertFalse(COMPLETED.handoverNeedsIdCheck(FulfilmentType.PICKUP));
    }

    @Test
    void aFailedDeliveryIsSentOutAgainNotCompleted() {
        assertEquals(ON_THE_WAY, FulfilmentStatus.DELIVERY_FAILED.next(FulfilmentType.DELIVERY));
        assertFalse(FulfilmentStatus.DELIVERY_FAILED.handoverNeedsIdCheck(FulfilmentType.DELIVERY));
        assertEquals("Delivery failed", FulfilmentStatus.DELIVERY_FAILED.label(FulfilmentType.DELIVERY));
        assertEquals("Send out again", FulfilmentStatus.DELIVERY_FAILED.actionLabel(FulfilmentType.DELIVERY));
    }

    @Test
    void theCustomerTrackerNeverShowsAFailedStep() {
        assertEquals(java.util.List.of(NEW, PACKING, READY, ON_THE_WAY, COMPLETED), steps(FulfilmentType.DELIVERY));
    }
}
