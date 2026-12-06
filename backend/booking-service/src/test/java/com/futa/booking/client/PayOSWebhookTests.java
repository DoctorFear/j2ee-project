package com.futa.booking.client;

import com.futa.booking.config.BookingProperties;
import com.futa.booking.exception.BusinessException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.payos.crypto.CryptoProviderImpl;
import vn.payos.model.webhooks.WebhookData;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class PayOSWebhookTests {
    @Test
    void verifiesTheSignatureBeforeAcceptingCallbackData() throws Exception {
        String checksumKey = UUID.randomUUID().toString();
        var properties = new BookingProperties();
        properties.getPayos().setChecksumKey(checksumKey);
        properties.getPayos().setClientId("test-client");
        properties.getPayos().setApiKey("test-api");
        var client = new PayOSClient(properties);

        var data = new ObjectMapper().createObjectNode()
                .put("orderCode", 42)
                .put("amount", 250000)
                .put("description", "Test booking")
                .put("accountNumber", "0000000000")
                .put("reference", "test-reference")
                .put("transactionDateTime", "2026-12-07 08:00:00")
                .put("currency", "VND")
                .put("paymentLinkId", "test-link")
                .put("code", "00")
                .put("desc", "Success");
        var mapper = new ObjectMapper();
        var values = new com.fasterxml.jackson.databind.ObjectMapper().readValue(data.toString(), WebhookData.class);
        String signature = new CryptoProviderImpl().createSignatureFromObj(values, checksumKey);
        var webhook = mapper.createObjectNode().put("code", "00").put("desc", "Success").put("signature", signature);
        webhook.set("data", data);

        assertThat(client.verifyWebhook(webhook)).isEqualTo(new PayOSClient.PaidEvent(42, 250000, "test-reference"));

        data.put("amount", 1);
        assertThatExceptionOfType(BusinessException.class).isThrownBy(() -> client.verifyWebhook(webhook))
                .satisfies(error -> assertThat(error.getCode()).isEqualTo("INVALID_PAYMENT_SIGNATURE"));
    }
}
