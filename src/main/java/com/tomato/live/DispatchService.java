package com.tomato.live;

import org.springframework.data.geo.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.domain.geo.Metrics;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
public class DispatchService {
 private static final Logger logger=LoggerFactory.getLogger(DispatchService.class);
 private final OrderRepository orders;
 private final RiderRepository riders;
 private final OfferRepository offers;
 private final StringRedisTemplate redis;
 private final EntityManager entityManager;

 DispatchService(OrderRepository orders,RiderRepository riders,OfferRepository offers,StringRedisTemplate redis,EntityManager entityManager){
  this.orders=orders;this.riders=riders;this.offers=offers;this.redis=redis;this.entityManager=entityManager;
 }

 @Scheduled(fixedDelay=1000)
 @Transactional
 public void expireAndRetry() {
  Instant now=Instant.now();
  for(var offer:offers.findByStatusAndExpiresAtLessThanEqual(Offer.Status.PENDING,now))offer.setStatus(Offer.Status.EXPIRED);
  for(var candidate:orders.findReadyForDispatch(OrderEntity.Status.READY,now))offerNext(candidate);
 }

 @Transactional
 public void offerNext(OrderEntity candidate) {
  var order=orders.findWithLockById(candidate.getId()).orElseThrow();
  entityManager.refresh(order,LockModeType.PESSIMISTIC_WRITE);
  if(order.getRider()!=null||order.getStatus()!=OrderEntity.Status.READY)return;
  Instant now=Instant.now();
  if(offers.findByOrderIdAndStatus(order.getId(),Offer.Status.PENDING).stream()
    .anyMatch(o->o.getExpiresAt().isAfter(now)))return;

  Set<UUID> previouslyOffered=new HashSet<>();
  for(var offer:offers.findByOrderIdAndStatusIn(order.getId(),List.of(Offer.Status.ACCEPTED,Offer.Status.REJECTED,Offer.Status.EXPIRED)))
   previouslyOffered.add(offer.getRider().getId());

  var center=new Point(order.getRestaurant().getLng(),order.getRestaurant().getLat());
  var nearby=redis.opsForGeo().radius("riders:geo",new Circle(center,new Distance(50,Metrics.KILOMETERS)));
  var sorted=nearby==null?List.<GeoResult<RedisGeoCommands.GeoLocation<String>>>of():nearby.getContent()
    .stream().sorted(Comparator.comparingDouble(r->r.getDistance().getValue())).toList();
  for(var result:sorted) {
   UUID riderId;
   try{riderId=UUID.fromString(result.getContent().getName());}catch(IllegalArgumentException e){continue;}
   if(previouslyOffered.contains(riderId)||!Boolean.TRUE.equals(redis.hasKey("rider:"+riderId+":ping")))continue;
   var rider=riders.findById(riderId).orElse(null);
   if(rider==null||!rider.isAvailable()||rider.getActiveOrders()>=rider.getCapacity())continue;
   var offer=new Offer();offer.setOrder(order);offer.setRider(rider);offer.setExpiresAt(now.plusSeconds(30));offers.save(offer);
   order.setNextDispatchAt(null);
   return;
  }
  int attempt=order.getDispatchAttempts()+1;
  order.setDispatchAttempts(attempt);
  order.setNextDispatchAt(now.plusSeconds(Math.min(60L,1L<<Math.min(attempt-1,6))));
  logger.info("No eligible rider for order {}; retry {} scheduled at {}",order.getId(),attempt,order.getNextDispatchAt());
 }

 @Transactional
 public boolean accept(UUID offerId,UUID riderUserId) {
  var offer=offers.findWithLockById(offerId).orElseThrow(()->new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.NOT_FOUND,"NOT_FOUND","Offer not found"));
  var riderRef=offer.getRider();
  if(!riderRef.getUser().getId().equals(riderUserId))throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.FORBIDDEN,"FORBIDDEN","Offer belongs to another rider");
  if(offer.getStatus()!=Offer.Status.PENDING)throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"OFFER_INACTIVE","Offer is no longer active");
  if(!offer.getExpiresAt().isAfter(Instant.now()))throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"OFFER_EXPIRED","Offer expired");
  var order=orders.findWithLockById(offer.getOrder().getId()).orElseThrow();
  entityManager.refresh(order,LockModeType.PESSIMISTIC_WRITE);
  var rider=riders.findWithLockById(riderRef.getId()).orElseThrow();
  entityManager.refresh(rider,LockModeType.PESSIMISTIC_WRITE);
  if(order.getRider()!=null||rider.getActiveOrders()>=rider.getCapacity()||order.getStatus()!=OrderEntity.Status.READY)
   throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"DISPATCH_CONFLICT","Order or rider unavailable");
  order.setRider(rider);
  rider.setActiveOrders(rider.getActiveOrders()+1);
  rider.setAvailable(rider.getActiveOrders()<rider.getCapacity());
  offer.setStatus(Offer.Status.ACCEPTED);
  return true;
 }
}
