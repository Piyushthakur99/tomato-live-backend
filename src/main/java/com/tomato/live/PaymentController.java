package com.tomato.live;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.security.MessageDigest;

@RestController @RequestMapping("/api/payments")
public class PaymentController {
 private final String secret;private final int replayWindow;private final PaymentEventRepository events;
 private final OrderRepository orders;private final ObjectMapper mapper;
 PaymentController(@Value("${app.webhook-secret}") String secret,@Value("${app.replay-window-seconds:300}") int replayWindow,
                   PaymentEventRepository events,OrderRepository orders,ObjectMapper mapper){this.secret=secret;this.replayWindow=replayWindow;this.events=events;this.orders=orders;this.mapper=mapper;}
 @PostMapping("/webhook")
 @Transactional
 public Map<String,Object> webhook(@RequestHeader("X-Signature") String signature,@RequestBody String raw){
  try{
   var parts=signature.split(",");Map<String,String> values=new HashMap<>();
   for(var p:parts){var i=p.indexOf('=');if(i>0)values.put(p.substring(0,i),p.substring(i+1));}
   long timestamp=Long.parseLong(values.getOrDefault("t","0"));
   long current=Instant.now().getEpochSecond();
   if(timestamp<current-replayWindow||timestamp>current+replayWindow)throw new ApiExceptionHandler.ApiException(HttpStatus.UNAUTHORIZED,"INVALID_SIGNATURE","Signature timestamp outside replay window");
   String expected=hmac(timestamp+"."+raw);
   String supplied=values.getOrDefault("v1","");
   if(!MessageDigest.isEqual(supplied.getBytes(StandardCharsets.US_ASCII),expected.getBytes(StandardCharsets.US_ASCII)))
    throw new ApiExceptionHandler.ApiException(HttpStatus.UNAUTHORIZED,"INVALID_SIGNATURE","Invalid webhook signature");
   JsonNode body=mapper.readTree(raw);
   String eventId=body.path("id").asText();
   if(eventId.isBlank())throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"INVALID_WEBHOOK","Webhook event ID is required");
   if(events.findByEventId(eventId).isPresent())return Map.of("id",eventId,"status","already_processed");
   if(!"payment.succeeded".equals(body.path("type").asText()))return Map.of("id",eventId,"status","ignored");
   JsonNode data=body.path("data");UUID orderId=UUID.fromString(data.path("order_id").asText());
   BigDecimal amount=new BigDecimal(data.path("amount").asText());
   var order=orders.findWithLockById(orderId).orElseThrow(()->new ApiExceptionHandler.ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND","Order not found"));
   if(events.findByEventId(eventId).isPresent())return Map.of("id",eventId,"status","already_processed");
   if(amount.compareTo(order.getTotal())!=0)throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"PAYMENT_AMOUNT_MISMATCH","Payment amount does not match order total");
   order.setPaymentVerified(true);if(order.getStatus()==OrderEntity.Status.PLACED)order.setStatus(OrderEntity.Status.ACCEPTED);
   orders.save(order);
   var event=new PaymentEvent();event.setEventId(eventId);events.save(event);
   return Map.of("id",eventId,"status","processed");
  }catch(ApiExceptionHandler.ApiException e){throw e;}catch(Exception e){throw new ApiExceptionHandler.ApiException(HttpStatus.BAD_REQUEST,"INVALID_WEBHOOK","Invalid webhook payload");}
 }
 private String hmac(String data)throws Exception{
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
  byte[] digest=mac.doFinal(data.getBytes(StandardCharsets.UTF_8));StringBuilder sb=new StringBuilder();
  for(byte b:digest)sb.append(String.format("%02x",b&0xff));return sb.toString();
 }
}
