package com.tomato.live;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
public class DispatchService {
 private final OrderRepository orders;private final RiderRepository riders;private final OfferRepository offers;
 private final StringRedisTemplate redis;
 DispatchService(OrderRepository orders,RiderRepository riders,OfferRepository offers,StringRedisTemplate redis){this.orders=orders;this.riders=riders;this.offers=offers;this.redis=redis;}

 public void queueReadyOrder(OrderEntity order){
  redis.opsForValue().setIfAbsent("dispatch:ready:"+order.getId(), "1");
  offerNext(order);
 }
 @Scheduled(fixedDelay=1000)
 public void expireAndRetry(){
  for(var offer:offers.findAll()){
   if(offer.getStatus()==Offer.Status.PENDING&&offer.getExpiresAt().isBefore(Instant.now())){
    offer.setStatus(Offer.Status.EXPIRED);offers.save(offer);
    if(offer.getOrder().getRider()==null) offerNext(offer.getOrder());
   }
  }
  for(var o:orders.findAll())if(o.getStatus()==OrderEntity.Status.READY&&o.getRider()==null) {
   redis.opsForValue().setIfAbsent("dispatch:ready:"+o.getId(),"1");offerNext(o);
  }
 }
 @Transactional
 public void offerNext(OrderEntity order){
  if(order.getRider()!=null||order.getStatus()!=OrderEntity.Status.READY)return;
  Set<UUID> offered=new HashSet<>();
  for(var active:offers.findByOrderIdAndStatus(order.getId(),Offer.Status.PENDING))offered.add(active.getRider().getId());
  for(var active:offers.findByOrderIdAndStatus(order.getId(),Offer.Status.REJECTED))offered.add(active.getRider().getId());
  for(var active:offers.findByOrderIdAndStatus(order.getId(),Offer.Status.EXPIRED))offered.add(active.getRider().getId());
  Rider chosen=null;
  for(var r:riders.findAll())if(!offered.contains(r.getId())&&r.isAvailable()&&r.getActiveOrders()<r.getCapacity()){chosen=r;break;}
  if(chosen==null)return;
  var offer=new Offer();offer.setOrder(order);offer.setRider(chosen);offer.setExpiresAt(Instant.now().plusSeconds(30));
  offers.save(offer);
 }
 @Transactional
 public boolean accept(UUID offerId,UUID riderUserId){
  var offer=offers.findWithLockById(offerId).orElseThrow(()->new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.NOT_FOUND,"NOT_FOUND","Offer not found"));
  var rider=offer.getRider();
  if(!rider.getUser().getId().equals(riderUserId))throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.FORBIDDEN,"FORBIDDEN","Offer belongs to another rider");
  if(offer.getStatus()!=Offer.Status.PENDING)throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"OFFER_INACTIVE","Offer is no longer active");
  if(offer.getExpiresAt().isBefore(Instant.now())){offer.setStatus(Offer.Status.EXPIRED);offers.save(offer);throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"OFFER_EXPIRED","Offer expired");}
  var order=orders.findWithLockById(offer.getOrder().getId()).orElseThrow();
  if(order.getRider()!=null||rider.getActiveOrders()>=rider.getCapacity()||order.getStatus()!=OrderEntity.Status.READY)
   throw new ApiExceptionHandler.ApiException(org.springframework.http.HttpStatus.CONFLICT,"DISPATCH_CONFLICT","Order or rider unavailable");
  order.setRider(rider);rider.setActiveOrders(rider.getActiveOrders()+1);rider.setAvailable(rider.getActiveOrders()<rider.getCapacity());
  riders.save(rider);orders.save(order);offer.setStatus(Offer.Status.ACCEPTED);offers.save(offer);
  redis.delete("dispatch:ready:"+order.getId());
  return true;
 }
}
