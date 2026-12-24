package com.tomato.live;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.UUID;

@RestController @RequestMapping("/api/support")
public class SupportController {
 private final OrderRepository orders;private final UserRepository users;private final StringRedisTemplate redis;
 private final double speed;
 SupportController(OrderRepository orders,UserRepository users,StringRedisTemplate redis,@Value("${app.eta-speed-kmph:25}") double speed){
  this.orders=orders;this.users=users;this.redis=redis;this.speed=speed;
 }
 @PostMapping("/ask")
 public ApiDtos.SupportResponse ask(@Valid @RequestBody ApiDtos.SupportRequest r,Authentication a){
  var u=users.findById(UUID.fromString(a.getName())).orElseThrow();
  if(u.getRole()!=UserAccount.Role.CUSTOMER)throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Customer role required");
  var order=r.orderId()==null?null:orders.findById(r.orderId()).orElse(null);
  if(order!=null&&u.getRole()==UserAccount.Role.CUSTOMER&&!order.getCustomer().getUser().getId().equals(u.getId()))
   throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Forbidden");
  if(order==null)return new ApiDtos.SupportResponse("The order information is currently unavailable.","UNKNOWN",null);
  String q=r.question().toLowerCase();
  if(q.contains("where")||q.contains("where is")||q.contains("track")){
   String answer="Order "+order.getId()+" is "+order.getStatus().name()+".";String rider=null;
   if(order.getRider()!=null){
    rider=order.getRider().getId().toString();var lat=redis.opsForValue().get("rider:"+rider+":lat");var lng=redis.opsForValue().get("rider:"+rider+":lng");
    if(lat!=null&&lng!=null){
     answer+=" Rider location is latitude "+lat+", longitude "+lng+".";
     int eta=etaMinutes(Double.parseDouble(lat),Double.parseDouble(lng),order.getDestinationLat(),order.getDestinationLng());
     answer+=" Estimated arrival is about "+eta+" minutes.";
    }
    else answer+=" Rider location information is currently unavailable.";
   }
   return new ApiDtos.SupportResponse(answer,"UNKNOWN",order.getId().toString());
  }
  if(q.contains("late")||q.contains("delay")){
   String classification=classify(order);
   return new ApiDtos.SupportResponse("The delay classification is "+classification+". This is based on current order status and rider availability.",""+classification,order.getId().toString());
  }
  return new ApiDtos.SupportResponse("The available order status is "+order.getStatus().name()+".","UNKNOWN",order.getId().toString());
 }
 private String classify(OrderEntity o){
  if(!o.isPaymentVerified()&&o.getStatus()==OrderEntity.Status.PLACED)return "PAYMENT_DELAY";
  if(o.getStatus()==OrderEntity.Status.ACCEPTED)return "RESTAURANT_PREPARATION_DELAY";
  if(o.getRider()==null&&o.getStatus()==OrderEntity.Status.READY)return "RIDER_UNAVAILABLE";
  if(o.getRider()!=null){
   if(!Boolean.TRUE.equals(redis.hasKey("rider:"+o.getRider().getId()+":ping")))return "RIDER_UNAVAILABLE";
   return "RIDER_TRAVEL_DELAY";
  }
  return "UNKNOWN";
 }
 private int etaMinutes(double lat1,double lng1,double lat2,double lng2){
  double dLat=Math.toRadians(lat2-lat1),dLng=Math.toRadians(lng2-lng1);
  double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLng/2)*Math.sin(dLng/2);
  double km=6371*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));
  return (int)Math.ceil(km/Math.max(speed,1)*60);
 }
}
