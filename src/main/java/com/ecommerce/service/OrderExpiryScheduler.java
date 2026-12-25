package com.ecommerce.service;

import com.ecommerce.repository.OrderRepository;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Instant;

/**
 * Periodically cancels online orders whose payment window has expired and releases their
 * reserved stock, coupon usage and pending payments.
 */
@ApplicationScoped
public class OrderExpiryScheduler {

    private static final Logger LOG = Logger.getLogger(OrderExpiryScheduler.class);

    @Inject
    OrderRepository orderRepository;

    @Inject
    OrderService orderService;

    @Scheduled(every = "60s", delayed = "20s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void expirePendingOrders() {
        var expired = orderRepository.findPendingExpired(Instant.now());
        for (var order : expired) {
            try {
                orderService.expireOrderIfPending(order.id);
            } catch (Exception e) {
                LOG.warnf(e, "Failed to expire pending order %s", order.orderNumber);
            }
        }
    }
}
