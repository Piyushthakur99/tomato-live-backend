package com.tomato.live;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

interface UserRepository extends JpaRepository<UserAccount,UUID>{ Optional<UserAccount> findByEmail(String email); }
interface CustomerRepository extends JpaRepository<Customer,UUID>{ Optional<Customer> findByUserId(UUID userId); }
interface RestaurantRepository extends JpaRepository<Restaurant,UUID>{ Optional<Restaurant> findByUserId(UUID userId); }
interface RiderRepository extends JpaRepository<Rider,UUID>{
 Optional<Rider> findByUserId(UUID userId);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 Optional<Rider> findWithLockById(UUID id);
}
interface OrderRepository extends JpaRepository<OrderEntity,UUID>{
 Optional<OrderEntity> findByIdempotencyKey(String key);
 List<OrderEntity> findByCustomerId(UUID customerId);
 List<OrderEntity> findByRiderId(UUID riderId);
 @Query("select o from OrderEntity o where o.status = :status and o.rider is null and (o.nextDispatchAt is null or o.nextDispatchAt <= :now)")
 List<OrderEntity> findReadyForDispatch(@Param("status") OrderEntity.Status status,@Param("now") Instant now);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 Optional<OrderEntity> findWithLockById(UUID id);
}
interface OfferRepository extends JpaRepository<Offer,UUID>{
 List<Offer> findByRiderIdAndStatus(UUID riderId, Offer.Status status);
 List<Offer> findByOrderIdAndStatus(UUID orderId, Offer.Status status);
 List<Offer> findByOrderIdAndStatusIn(UUID orderId, Collection<Offer.Status> statuses);
 List<Offer> findByStatusAndExpiresAtLessThanEqual(Offer.Status status,Instant now);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 Optional<Offer> findWithLockById(UUID id);
}
interface PaymentEventRepository extends JpaRepository<PaymentEvent,UUID>{ Optional<PaymentEvent> findByEventId(String eventId); }
interface OrderAuditRepository extends JpaRepository<OrderAudit,UUID>{}
