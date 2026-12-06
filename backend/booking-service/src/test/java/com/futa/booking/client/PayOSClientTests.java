package com.futa.booking.client;

import com.futa.booking.config.BookingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import vn.payos.PayOS;
import vn.payos.model.v2.paymentRequests.PaymentLink;
import vn.payos.model.v2.paymentRequests.PaymentLinkStatus;
import vn.payos.service.blocking.v2.paymentRequests.PaymentRequestsService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PayOSClientTests {
    @Test
    void missingCredentialsDoNotConfirmLinkCancellation() {
        var client = new PayOSClient(new BookingProperties());

        assertThat(client.cancelPaymentLink(42, "Test")).isFalse();
    }

    @Test
    void sdkFailureDoesNotConfirmLinkCancellation() {
        var requests = mock(PaymentRequestsService.class);
        when(requests.cancel(42L, "Test")).thenThrow(new IllegalStateException("Connection failed"));

        assertThat(clientWith(requests).cancelPaymentLink(42, "Test")).isFalse();
    }

    @Test
    void onlyCancelledLinkStatusConfirmsLinkCancellation() {
        var requests = mock(PaymentRequestsService.class);
        var paid = new PaymentLink();
        paid.setStatus(PaymentLinkStatus.PAID);
        var cancelled = new PaymentLink();
        cancelled.setStatus(PaymentLinkStatus.CANCELLED);
        when(requests.cancel(42L, "Test")).thenReturn(paid, cancelled);
        var client = clientWith(requests);

        assertThat(client.cancelPaymentLink(42, "Test")).isFalse();
        assertThat(client.cancelPaymentLink(42, "Test")).isTrue();
    }

    private PayOSClient clientWith(PaymentRequestsService requests) {
        var sdk = mock(PayOS.class);
        when(sdk.paymentRequests()).thenReturn(requests);
        var client = new PayOSClient(new BookingProperties());
        ReflectionTestUtils.setField(client, "payOS", sdk);
        return client;
    }
}
