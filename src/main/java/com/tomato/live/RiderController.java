package com.tomato.live;

import jakarta.validation.Valid;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.geo.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.scheduling.annotation.Scheduled;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@RestController @RequestMapping("/api/riders")
public class RiderController {
 private final RiderRepository riders;private final OfferRepository offers;private final UserRepository users;
 private final StringRedisTemplate redis;private final TrackingService tracking;
 private final DispatchService dispatch;
 private final OrderRepository orders;
 RiderController(RiderRepository riders,OfferRepository offers,UserRepository users,StringRedisTemplate redis,TrackingService tracking,DispatchService dispatch,OrderRepository orders){
  this.riders=riders;this.offers=offers;this.users=users;this.redis=redis;this.tracking=tracking;this.dispatch=dispatch;this.orders=orders;
 }
 private UUID uid(Authentication a){return UUID.fromString(a.getName());}
 private Rider own(UUID id,Authentication a){
  var rider=riders.findById(id).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Rider not found"));
  if(!rider.getUser().getId().equals(uid(a)))throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
  return rider;
 }
 @PostMapping("/{id}/location")
 public Map<String,Object> location(@PathVariable UUID id,@Valid @RequestBody ApiDtos.LocationRequest r,Authentication a){
  var rider=own(id,a);
  try{
   var ping=Instant.parse(r.timestamp());
   if(ping.isAfter(Instant.now().plusSeconds(5)))throw new IllegalArgumentException("Location timestamp is in the future");
   redis.opsForGeo().add("riders:geo",new Point(r.longitude(),r.latitude()),id.toString());
   redis.opsForValue().set("rider:"+id+":ping",r.timestamp(),60,TimeUnit.SECONDS);
   redis.opsForValue().set("rider:"+id+":lat",String.valueOf(r.latitude()),60,TimeUnit.SECONDS);
   redis.opsForValue().set("rider:"+id+":lng",String.valueOf(r.longitude()),60,TimeUnit.SECONDS);
   for(var order:orders.findByRiderId(id))tracking.send(order);
  }catch(IllegalArgumentException e){throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"VALIDATION_ERROR","Invalid location timestamp");}
  catch(Exception e){throw new ApiExceptionHandler.ApiException(HttpStatus.SERVICE_UNAVAILABLE,"REDIS_UNAVAILABLE","Location service unavailable");}
  return Map.of("id",id.toString(),"latitude",r.latitude(),"longitude",r.longitude(),"timestamp",r.timestamp());
 }
 @GetMapping("/{id}/offers")
 public ApiDtos.OffersView offers(@PathVariable UUID id,Authentication a){
  own(id,a);var list=offers.findByRiderIdAndStatus(id,Offer.Status.PENDING).stream()
   .filter(o->o.getExpiresAt().isAfter(Instant.now())).map(o->new ApiDtos.OfferView(o.getId().toString(),o.getOrder().getId().toString())).toList();
  return new ApiDtos.OffersView(list);
 }
 @PostMapping("/{id}/offers/{offerId}/accept")
 public Map<String,Object> accept(@PathVariable UUID id,@PathVariable UUID offerId,Authentication a){
  own(id,a);dispatch.accept(offerId,uid(a));var offer=offers.findById(offerId).orElseThrow();
  return Map.of("offer_id",offerId.toString(),"order_id",offer.getOrder().getId().toString(),"status","ACCEPTED");
 }
  @Scheduled(fixedDelay=5000)
  public void markOffline(){
   for(var rider:riders.findAll()){
    Boolean ping=redis.hasKey("rider:"+rider.getId()+":ping");
    boolean available=Boolean.TRUE.equals(ping)&&rider.getActiveOrders()<rider.getCapacity();
    if(rider.isAvailable()!=available){rider.setAvailable(available);riders.save(rider);}
   }
  }
}
