package com.tomato.live;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class TomatoLiveApplicationTests {
 @Autowired TestRestTemplate rest;
 @Test void healthAndRegistrationAndLogin(){
  assertEquals(HttpStatus.OK,rest.getForEntity("/actuator/health",Map.class).getStatusCode());
  String email="test-"+UUID.randomUUID()+"@example.com";
  var reg=new ApiDtos.RegisterRequest(email,"password123","CUSTOMER");
  var registered=rest.postForEntity("/api/auth/register",reg,ApiDtos.AuthResponse.class);
  assertEquals(HttpStatus.OK,registered.getStatusCode());
  assertNotNull(registered.getBody().token());
  var login=rest.postForEntity("/api/auth/login",new ApiDtos.LoginRequest(email,"password123"),ApiDtos.AuthResponse.class);
  assertEquals(HttpStatus.OK,login.getStatusCode());
 }
 @Test void openApiAndInvalidWebhookSignature(){
  assertEquals(HttpStatus.OK,rest.getForEntity("/v3/api-docs",Map.class).getStatusCode());
  HttpHeaders h=new HttpHeaders();h.setContentType(MediaType.APPLICATION_JSON);h.set("X-Signature","t="+System.currentTimeMillis()/1000+",v1=0000");
  var res=rest.exchange("/api/payments/webhook",HttpMethod.POST,new org.springframework.http.HttpEntity<>("{\"id\":\"bad\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""+UUID.randomUUID()+"\",\"amount\":250}}",h),Map.class);
  assertTrue(res.getStatusCode().is4xxClientError());
 }
}
