package com.tomato.live;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.*;

interface UserRepository extends JpaRepository<UserAccount,UUID>{ Optional<UserAccount> findByEmail(String email); }
interface CustomerRepository extends JpaRepository<Customer,UUID>{ Optional<Customer> findByUserId(UUID userId); }
interface RestaurantRepository extends JpaRepository<Restaurant,UUID>{ Optional<Restaurant> findByUserId(UUID userId); }
interface RiderRepository extends JpaRepository<Rider,UUID>{ Optional<Rider> findByUserId(UUID userId); }
interface OrderRepository extends JpaRepository<OrderEntity,UUID>{
 Optional<OrderEntity> findByIdempotencyKey(String key);
 List<OrderEntity> findByCustomerId(UUID customerId);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 Optional<OrderEntity> findWithLockById(UUID id);
}
interface OfferRepository extends JpaRepository<Offer,UUID>{
 List<Offer> findByRiderIdAndStatus(UUID riderId, Offer.Status status);
 List<Offer> findByOrderIdAndStatus(UUID orderId, Offer.Status status);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 Optional<Offer> findWithLockById(UUID id);
}
interface PaymentEventRepository extends JpaRepository<PaymentEvent,UUID>{ Optional<PaymentEvent> findByEventId(String eventId); }
