package com.tomato.live;

import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.UUID;

@RestController @RequestMapping("/api/orders")
public class TrackingController {
 private final OrderRepository orders;private final UserRepository users;private final TrackingService tracking;
 TrackingController(OrderRepository orders,UserRepository users,TrackingService tracking){this.orders=orders;this.users=users;this.tracking=tracking;}
 @GetMapping(value="/{id}/track",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
 public SseEmitter track(@PathVariable UUID id,Authentication a){
  var order=orders.findById(id).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Order not found"));
  var u=users.findById(UUID.fromString(a.getName())).orElseThrow();
  if(u.getRole()==UserAccount.Role.CUSTOMER&&!order.getCustomer().getUser().getId().equals(u.getId()))
   throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
  var emitter=tracking.subscribe(id);
  try{emitter.send(SseEmitter.event().name("tracking").data(
    new ApiDtos.TrackView(id.toString(),order.getStatus().name(),order.getRider()==null?null:order.getRider().getId().toString(),
      null,null,0,java.time.Instant.now().toString())));}catch(Exception e){throw new ApiExceptionHandler.ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"SSE_ERROR","Tracking unavailable");}
  return emitter;
 }
}
