package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.PaymentWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, Long> {

    boolean existsByProviderAndProviderTxId(String provider, String providerTxId);
}
