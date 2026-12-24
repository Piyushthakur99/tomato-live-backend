package com.tomato.live;

import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api")
public class OrderController {
 private final OrderRepository orders;private final CustomerRepository customers;private final RestaurantRepository restaurants;
 private final RiderRepository riders;private final UserRepository users;
 private final DispatchService dispatch;private final TrackingService tracking;
 OrderController(OrderRepository orders,CustomerRepository customers,RestaurantRepository restaurants,RiderRepository riders,UserRepository users,DispatchService dispatch,TrackingService tracking){
  this.orders=orders;this.customers=customers;this.restaurants=restaurants;this.riders=riders;this.users=users;this.dispatch=dispatch;this.tracking=tracking;
 }
 private UUID uid(Authentication a){return UUID.fromString(a.getName());}
 private UserAccount user(Authentication a){return users.findById(uid(a)).orElseThrow();}
 private void customerOwns(OrderEntity o,Authentication a){
  if(!o.getCustomer().getUser().getId().equals(uid(a))) throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
 }
 @PostMapping("/orders")
 @Transactional
 public ResponseEntity<ApiDtos.OrderView> create(@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody ApiDtos.CreateOrderRequest r,Authentication a){
  var existing=orders.findByIdempotencyKey(key);if(existing.isPresent()) return ResponseEntity.ok(view(existing.get()));
  var u=user(a);if(u.getRole()!=UserAccount.Role.CUSTOMER) throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Customer role required");
  var c=customers.findByUserId(u.getId()).orElseThrow();
  var rest=restaurants.findById(r.restaurantId()).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Restaurant not found"));
  var o=new OrderEntity();o.setCustomer(c);o.setRestaurant(rest);o.setTotal(r.total());o.setIdempotencyKey(key);
  if(r.destinationLat()!=null)o.setDestinationLat(r.destinationLat());if(r.destinationLng()!=null)o.setDestinationLng(r.destinationLng());
  o=orders.save(o);
  return ResponseEntity.status(HttpStatus.CREATED).body(view(o));
 }
 @GetMapping("/orders/{id}")
 public ApiDtos.OrderView get(@PathVariable UUID id,Authentication a){
  var o=orders.findById(id).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Order not found"));
  var u=user(a);
  if(u.getRole()==UserAccount.Role.CUSTOMER) customerOwns(o,a);
  if(u.getRole()==UserAccount.Role.RESTAURANT && !o.getRestaurant().getUser().getId().equals(uid(a)))throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
  if(u.getRole()==UserAccount.Role.RIDER && (o.getRider()==null||!o.getRider().getUser().getId().equals(uid(a))))throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
  return view(o);
 }
 @PostMapping("/orders/{id}/status")
 @Transactional
 public ApiDtos.OrderView status(@PathVariable UUID id,@Valid @RequestBody ApiDtos.StatusRequest r,Authentication a){
  var o=orders.findById(id).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Order not found"));
  var u=user(a);OrderEntity.Status next;
  try{next=OrderEntity.Status.valueOf(r.status().toUpperCase());}catch(Exception e){throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"VALIDATION_ERROR","Invalid status");}
  if(next==OrderEntity.Status.ACCEPTED&&!o.isPaymentVerified())throw new ApiExceptionHandler.ApiException(HttpStatus.CONFLICT,"PAYMENT_REQUIRED","Payment has not been verified");
  if(next==OrderEntity.Status.CANCELLED||next==OrderEntity.Status.REJECTED){
   if(o.getStatus()==OrderEntity.Status.DELIVERED)throw conflict();
   if(next==OrderEntity.Status.CANCELLED&&u.getRole()==UserAccount.Role.CUSTOMER&&o.getStatus()!=OrderEntity.Status.PLACED)throw conflict();
   if(u.getRole()==UserAccount.Role.RESTAURANT&&o.getStatus()==OrderEntity.Status.READY)throw conflict();
   o.setStatus(next);return view(o);
  }
  if(!legal(o.getStatus(),next))throw conflict();
  if(u.getRole()==UserAccount.Role.RESTAURANT && !o.getRestaurant().getUser().getId().equals(uid(a)))throw forbidden();
  o.setStatus(next);orders.save(o);
  if(next==OrderEntity.Status.READY)dispatch.queueReadyOrder(o);
  tracking.send(o,null,null,null);
  return view(o);
 }
 private boolean legal(OrderEntity.Status c,OrderEntity.Status n){
  return c==OrderEntity.Status.PLACED&&n==OrderEntity.Status.ACCEPTED||
         c==OrderEntity.Status.ACCEPTED&&n==OrderEntity.Status.READY||
         c==OrderEntity.Status.READY&&n==OrderEntity.Status.PICKED_UP||
         c==OrderEntity.Status.PICKED_UP&&n==OrderEntity.Status.DELIVERED;
 }
 private ApiExceptionHandler.ApiException conflict(){return new ApiExceptionHandler.ApiException(HttpStatus.CONFLICT,"INVALID_TRANSITION","Invalid order transition");}
 private ApiExceptionHandler.ApiException forbidden(){return new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");}
 private ApiDtos.OrderView view(OrderEntity o){return new ApiDtos.OrderView(o.getId().toString(),o.getStatus().name(),o.getTotal(),
  o.getCustomer().getId().toString(),o.getRestaurant().getId().toString(),o.getRider()==null?null:o.getRider().getId().toString());}
}
