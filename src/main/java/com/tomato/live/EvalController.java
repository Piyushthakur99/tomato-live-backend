package com.tomato.live;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@RestController @RequestMapping("/api/eval")
public class EvalController {
 private final boolean enabled;private final UserRepository users;private final CustomerRepository customers;
 private final RestaurantRepository restaurants;private final RiderRepository riders;private final PasswordEncoder passwords;
 private final JwtService jwt;private final StringRedisTemplate redis;
 EvalController(@Value("${app.eval-enabled:false}") boolean enabled,UserRepository users,CustomerRepository customers,
  RestaurantRepository restaurants,RiderRepository riders,PasswordEncoder passwords,JwtService jwt,StringRedisTemplate redis){
  this.enabled=enabled;this.users=users;this.customers=customers;this.restaurants=restaurants;this.riders=riders;this.passwords=passwords;this.jwt=jwt;this.redis=redis;
 }
 @PostMapping("/actors")
 @Transactional
 public ApiDtos.EvalResponse actors(@Valid @RequestBody ApiDtos.EvalRequest r){
  if(!enabled)throw new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Evaluation actor generation is disabled");
  var riderActors=new ArrayList<ApiDtos.EvalActor>();var restaurantActors=new ArrayList<ApiDtos.EvalActor>();var customerActors=new ArrayList<ApiDtos.EvalActor>();
  for(int i=0;i<r.restaurants();i++){
   var u=user("eval_rest_"+UUID.randomUUID(),UserAccount.Role.RESTAURANT);var rr=new Restaurant();rr.setUser(u);rr.setLat(r.near().lat());rr.setLng(r.near().lng());rr=restaurants.save(rr);
   restaurantActors.add(new ApiDtos.EvalActor(rr.getId().toString(),jwt.createToken(u),null));
  }
  for(int i=0;i<r.customers();i++){
   var u=user("eval_customer_"+UUID.randomUUID(),UserAccount.Role.CUSTOMER);var c=new Customer();c.setUser(u);customers.save(c);
   customerActors.add(new ApiDtos.EvalActor(c.getId().toString(),jwt.createToken(u),null));
  }
  int capacity=r.rider_capacity()==null?2:r.rider_capacity();
  for(int i=0;i<r.riders();i++){
   var u=user("eval_rider_"+UUID.randomUUID(),UserAccount.Role.RIDER);var rr=new Rider();rr.setUser(u);rr.setCapacity(capacity);rr=riders.save(rr);
   redis.opsForGeo().add("riders:geo",new Point(r.near().lng(),r.near().lat()),rr.getId().toString());
   redis.opsForValue().set("rider:"+rr.getId()+":ping","eval",60,TimeUnit.SECONDS);
   redis.opsForValue().set("rider:"+rr.getId()+":lat",String.valueOf(r.near().lat()),60,TimeUnit.SECONDS);
   redis.opsForValue().set("rider:"+rr.getId()+":lng",String.valueOf(r.near().lng()),60,TimeUnit.SECONDS);
   riderActors.add(new ApiDtos.EvalActor(rr.getId().toString(),jwt.createToken(u),capacity));
  }
  return new ApiDtos.EvalResponse(riderActors,restaurantActors,customerActors);
 }
 private UserAccount user(String email,UserAccount.Role role){var u=new UserAccount();u.setEmail(email+"@eval.local");u.setPasswordHash(passwords.encode("eval-password"));u.setRole(role);return users.save(u);}
}
