package com.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Unit tests for the order saga. No database, Kafka or network. */
@ExtendWith(MockitoExtension.class)
class OrderProcessorTest {
    private static final BigDecimal TOTAL = new BigDecimal("499.00");

    @Mock OrderRepository orders;
    @Mock InventoryClient inventory;
    @Mock PaymentClient payments;

    private OrderProcessor processor;
    private Order order;

    @BeforeEach
    void setUp() {
        processor = new OrderProcessor(orders, inventory, payments);
        order = new Order(5L, "key-1", 7L, 1, TOTAL);
        ReflectionTestUtils.setField(order, "id", 1L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
    }

    private void savingReturnsTheOrder() {
        when(orders.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void confirmsOrderWhenStockAndPaymentSucceed() {
        savingReturnsTheOrder();
        when(inventory.reserve(1L, 7L, 1)).thenReturn(true);
        when(payments.charge(1L, TOTAL)).thenReturn(true);

        processor.process("1");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventory, never()).release(1L);
    }

    @Test
    void rejectsOrderWhenSoldOutAndNeverCharges() {
        savingReturnsTheOrder();
        when(inventory.reserve(1L, 7L, 1)).thenReturn(false);

        processor.process("1");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        verifyNoInteractions(payments);
    }

    @Test
    void returnsStockWhenPaymentIsDeclined() {
        savingReturnsTheOrder();
        when(inventory.reserve(1L, 7L, 1)).thenReturn(true);
        when(payments.charge(1L, TOTAL)).thenReturn(false);

        processor.process("1");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        verify(inventory).release(1L);
    }

    @Test
    void ignoresRedeliveredMessageForFinishedOrder() {
        order.changeStatus(OrderStatus.CONFIRMED);

        processor.process("1");

        verifyNoInteractions(inventory, payments);
    }

    @Test
    void resumesAtPaymentWhenStockIsAlreadyReserved() {
        savingReturnsTheOrder();
        order.changeStatus(OrderStatus.RESERVED);
        when(payments.charge(1L, TOTAL)).thenReturn(true);

        processor.process("1");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verifyNoInteractions(inventory);
    }

    @Test
    void deadLetterReturnsStockAndFailsThePayment() {
        order.changeStatus(OrderStatus.RESERVED);

        processor.failed("1");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        verify(inventory).release(1L);
        verify(orders).save(order);
    }
}
