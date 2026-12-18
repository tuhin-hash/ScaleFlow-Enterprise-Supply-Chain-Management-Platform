package com.scaleflow.payment.repository;

import com.scaleflow.payment.domain.Refund;
import com.scaleflow.payment.domain.RefundStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface RefundRepository extends JpaRepository<Refund, UUID> {
    Optional<Refund> findByPaymentIdAndIdempotencyKey(UUID paymentId, String idempotencyKey);

    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM Refund r WHERE r.paymentId = :paymentId AND r.status = :status")
    BigDecimal sumAmountByPaymentIdAndStatus(@Param("paymentId") UUID paymentId, @Param("status") RefundStatus status);
}
