package com.tomato.live;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController @RequestMapping("/api/auth")
public class AuthController {
 private final UserRepository users;private final CustomerRepository customers;private final RestaurantRepository restaurants;
 private final RiderRepository riders;private final PasswordEncoder passwords;private final JwtService jwt;
 AuthController(UserRepository users,CustomerRepository customers,RestaurantRepository restaurants,RiderRepository riders,PasswordEncoder passwords,JwtService jwt){
  this.users=users;this.customers=customers;this.restaurants=restaurants;this.riders=riders;this.passwords=passwords;this.jwt=jwt;
 }
 @PostMapping("/register")
 @Transactional
 public ResponseEntity<ApiDtos.AuthResponse> register(@Valid @RequestBody ApiDtos.RegisterRequest r){
  if(users.findByEmail(r.email()).isPresent()) throw new ApiExceptionHandler.ApiException(HttpStatus.CONFLICT,"EMAIL_EXISTS","Email already registered");
  var u=new UserAccount();u.setEmail(r.email());u.setPasswordHash(passwords.encode(r.password()));
  try{u.setRole(UserAccount.Role.valueOf(r.role().toUpperCase()));}catch(Exception e){throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"VALIDATION_ERROR","Invalid role");}
  if(u.getRole()==UserAccount.Role.ADMIN)throw new ApiExceptionHandler.ApiException(HttpStatus.FORBIDDEN,"FORBIDDEN","Admin accounts cannot be self-registered");
  u=users.save(u);
  if(u.getRole()==UserAccount.Role.CUSTOMER){var c=new Customer();c.setUser(u);customers.save(c);}
  if(u.getRole()==UserAccount.Role.RESTAURANT){var rr=new Restaurant();rr.setUser(u);restaurants.save(rr);}
  if(u.getRole()==UserAccount.Role.RIDER){var rr=new Rider();rr.setUser(u);riders.save(rr);}
  return ResponseEntity.ok(new ApiDtos.AuthResponse(jwt.createToken(u),u.getId().toString(),u.getRole().name()));
 }
 @PostMapping("/login")
 public ApiDtos.AuthResponse login(@Valid @RequestBody ApiDtos.LoginRequest r){
  var u=users.findByEmail(r.email()).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","Invalid credentials"));
  if(!passwords.matches(r.password(),u.getPasswordHash())) throw new ApiExceptionHandler.ApiException(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","Invalid credentials");
  return new ApiDtos.AuthResponse(jwt.createToken(u),u.getId().toString(),u.getRole().name());
 }
}
