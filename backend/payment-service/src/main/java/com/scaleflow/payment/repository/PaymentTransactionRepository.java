package com.scaleflow.payment.repository;

import com.scaleflow.payment.domain.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {
    List<PaymentTransaction> findAllByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}
