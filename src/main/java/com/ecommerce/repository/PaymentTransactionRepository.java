package com.ecommerce.repository;

import com.ecommerce.entity.PaymentTransaction;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class PaymentTransactionRepository implements PanacheRepository<PaymentTransaction> {

    public boolean existsByGatewayEventId(String gatewayEventId) {
        return count("gatewayEventId", gatewayEventId) > 0;
    }

    public List<PaymentTransaction> findByPaymentId(Long paymentId) {
        return find("payment.id = ?1 order by id asc", paymentId).list();
    }
}
