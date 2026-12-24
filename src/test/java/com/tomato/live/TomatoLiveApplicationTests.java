package com.tomato.live;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.domain.geo.Metrics;
import org.springframework.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.context.ApplicationContext;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={"app.eval-enabled=true"})
class TomatoLiveApplicationTests {
 private static final String TEST_JWT_SECRET = generateTestSecret();
 private static final String TEST_WEBHOOK_SECRET = generateTestSecret();

 private static String generateTestSecret() {
  byte[] secret = new byte[48];
  new java.security.SecureRandom().nextBytes(secret);
  return Base64.getEncoder().encodeToString(secret);
 }

 @DynamicPropertySource
 static void testSecrets(DynamicPropertyRegistry registry) {
  registry.add("app.jwt-secret", () -> TEST_JWT_SECRET);
  registry.add("app.webhook-secret", () -> TEST_WEBHOOK_SECRET);
 }

 @Autowired TestRestTemplate rest;
 @Autowired OrderRepository orders;
 @Autowired RiderRepository riders;
 @Autowired OfferRepository offers;
 @Autowired UserRepository users;
 @Autowired CustomerRepository customers;
 @Autowired RestaurantRepository restaurants;
 @Autowired PaymentEventRepository paymentEvents;
 @Autowired OrderAuditRepository audits;
 @Autowired DispatchService dispatch;
 @Autowired RiderController riderController;
 @Autowired TrackingService tracking;
 @Autowired TrackingController trackingController;
 @Autowired ApplicationContext applicationContext;
 @Autowired PasswordEncoder passwordEncoder;
 @MockitoBean StringRedisTemplate redis;
 private GeoOperations<String,String> geo;
 private ValueOperations<String,String> values;

 @BeforeEach void cleanDatabase(){
  offers.deleteAll();audits.deleteAll();paymentEvents.deleteAll();orders.deleteAll();
  customers.deleteAll();restaurants.deleteAll();riders.deleteAll();users.deleteAll();
  geo=mock(GeoOperations.class);values=mock(ValueOperations.class);
  when(redis.opsForGeo()).thenReturn(geo);when(redis.opsForValue()).thenReturn(values);
  when(redis.hasKey(anyString())).thenReturn(true);
  when(values.setIfAbsent(anyString(),anyString())).thenReturn(true);
 }

 @Test void registrationLoginAndOpenApi(){
  assertTrue(applicationContext.getBeansOfType(UserDetailsService.class).isEmpty());
  assertEquals(HttpStatus.OK,rest.getForEntity("/actuator/health",Map.class).getStatusCode());
  assertEquals(HttpStatus.OK,rest.getForEntity("/v3/api-docs",Map.class).getStatusCode());
  String email="customer-"+UUID.randomUUID()+"@example.com";
  var registered=rest.postForEntity("/api/auth/register",Map.of("email",email,"password","password123","role","CUSTOMER"),ApiDtos.AuthResponse.class);
  assertEquals(HttpStatus.OK,registered.getStatusCode());
  var account=users.findByEmail(email).orElseThrow();
  assertNotEquals("password123",account.getPasswordHash());
  assertTrue(passwordEncoder.matches("password123",account.getPasswordHash()));
  assertEquals(HttpStatus.OK,rest.postForEntity("/api/auth/login",Map.of("email",email,"password","password123"),ApiDtos.AuthResponse.class).getStatusCode());
  var admin=rest.postForEntity("/api/auth/register",Map.of("email","admin-"+UUID.randomUUID()+"@example.com","password","password123","role","ADMIN"),Map.class);
  assertEquals(HttpStatus.FORBIDDEN,admin.getStatusCode());
 }

 @Test void jwtAuthenticationRejectsInvalidTokensAndEnforcesRiderRole(){
  var actors=actors(1,1,1,2);
  String orderId=createOrder(actors.customers().getFirst(),actors.restaurants().getFirst());
  String orderPath="/api/orders/"+orderId;
  assertEquals(HttpStatus.OK,get(orderPath,actors.customers().getFirst().token(),Map.class).getStatusCode());
  assertEquals(HttpStatus.UNAUTHORIZED,get(orderPath,"not-a-valid-jwt",Map.class).getStatusCode());
  String offersPath="/api/riders/"+actors.riders().getFirst().id()+"/offers";
  assertEquals(HttpStatus.OK,get(offersPath,actors.riders().getFirst().token(),Map.class).getStatusCode());
  assertEquals(HttpStatus.FORBIDDEN,get(offersPath,actors.customers().getFirst().token(),Map.class).getStatusCode());
 }

 @Test void healthzIsPublic(){
  var response=rest.getForEntity("/healthz",String.class);
  assertEquals(HttpStatus.OK,response.getStatusCode());
  assertEquals("ok",response.getBody());
 }

 @Test void evalActorsArePersistedAndReturnWorkingRoleTokens(){
  var actors=actors(1,1,1,3);
  assertTrue(users.findById(UUID.fromString(subject(actors.customers().getFirst().token()))).isPresent());
  assertEquals(3,actors.riders().getFirst().capacity());
  assertEquals(1,riders.count());
  var location=post("/api/riders/"+actors.riders().getFirst().id()+"/location",
    Map.of("latitude",23.26,"longitude",77.42,"timestamp",Instant.now().toString()),actors.riders().getFirst().token(),Map.class);
  assertEquals(HttpStatus.OK,location.getStatusCode());
  verify(geo,times(2)).add(eq("riders:geo"),any(Point.class),eq(actors.riders().getFirst().id()));
 }

 @Test void orderCreationIsIdempotentAndStateChangesAreAuthorized(){
  var a=actors(1,1,2,2);var first=a.customers().get(0);var second=a.customers().get(1);var restaurant=a.restaurants().getFirst();
  var payload=Map.of("restaurantId",restaurant.id(),"total",250.00);
  var idemHeaders=new HttpHeaders();idemHeaders.set("Idempotency-Key","same-key");
  var created=post("/api/orders",payload,first.token(),Map.class,idemHeaders);
  assertEquals(HttpStatus.CREATED,created.getStatusCode());
  var repeated=post("/api/orders",payload,first.token(),Map.class,idemHeaders);
  assertEquals(HttpStatus.OK,repeated.getStatusCode());
  assertEquals(created.getBody().get("id"),repeated.getBody().get("id"));
  var collision=post("/api/orders",payload,second.token(),Map.class,idemHeaders);
  assertEquals(HttpStatus.CONFLICT,collision.getStatusCode());
  String orderId=(String)created.getBody().get("id");
  var unauthenticated=rest.getForEntity("/api/orders/"+orderId,Map.class);
  assertEquals(HttpStatus.UNAUTHORIZED,unauthenticated.getStatusCode());
  assertEquals("UNAUTHORIZED",unauthenticated.getBody().get("error"));
  assertEquals(HttpStatus.CONFLICT,post("/api/orders/"+orderId+"/status",Map.of("status","READY"),restaurant.token(),Map.class).getStatusCode());
  assertEquals(HttpStatus.FORBIDDEN,post("/api/orders/"+orderId+"/status",Map.of("status","CANCELLED"),second.token(),Map.class).getStatusCode());
  assertEquals(HttpStatus.FORBIDDEN,get("/api/orders/"+orderId,second.token(),Map.class).getStatusCode());
 }

 @Test void webhookRequiresSignatureProcessesPaymentAndDeduplicatesEvents(){
  var actors=actors(1,1,1,2);String orderId=createOrder(actors.customers().getFirst(),actors.restaurants().getFirst());
  String raw=paymentBody("event-"+UUID.randomUUID(),orderId,"250.00");
  var invalid=webhook(raw,"t="+Instant.now().getEpochSecond()+",v1=0000");
  assertEquals(HttpStatus.UNAUTHORIZED,invalid.getStatusCode());
  String mismatched=paymentBody("wrong-amount-"+UUID.randomUUID(),orderId,"1.00");
  assertEquals(HttpStatus.BAD_REQUEST,webhook(mismatched,signature(mismatched)).getStatusCode());
  assertEquals(OrderEntity.Status.PLACED,orders.findById(UUID.fromString(orderId)).orElseThrow().getStatus());
  String signature=signature(raw);
  assertEquals(HttpStatus.OK,webhook(raw,signature).getStatusCode());
  assertEquals(OrderEntity.Status.ACCEPTED,orders.findById(UUID.fromString(orderId)).orElseThrow().getStatus());
  var duplicate=webhook(raw,signature);
  assertEquals("already_processed",duplicate.getBody().get("status"));
  assertEquals(1,paymentEvents.count());
 }

 @Test void locationExpiryAndSseTrackingAreBehavioral() throws Exception {
  var a=actors(1,1,2,2);var rider=a.riders().getFirst();
  var orderId=createOrder(a.customers().getFirst(),a.restaurants().getFirst());
  assertEquals(HttpStatus.OK,post("/api/riders/"+rider.id()+"/location",
    Map.of("latitude",23.26,"longitude",77.42,"timestamp",Instant.now().toString()),rider.token(),Map.class).getStatusCode());
  when(redis.hasKey("rider:"+rider.id()+":ping")).thenReturn(false);
  riderController.markOffline();
  assertFalse(riders.findById(UUID.fromString(rider.id())).orElseThrow().isAvailable());
  var otherCustomer=new UsernamePasswordAuthenticationToken(subject(a.customers().get(1).token()),"",
    List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
  var denied=assertThrows(ApiExceptionHandler.ApiException.class,
    ()->trackingController.track(UUID.fromString(orderId),otherCustomer));
  assertEquals(403,denied.status.value());
  assertTrue(readFirstSseEvent("/api/orders/"+orderId+"/track",a.customers().getFirst().token()).contains(orderId));
  tracking.complete(UUID.fromString(orderId));
 }

 @Test void dispatchChoosesNearestAndRejectsExpiredOffers(){
  var a=actors(2,1,1,1);var nearest=a.riders().get(1);var farther=a.riders().get(0);
  setGeoDistances(new String[]{farther.id(),nearest.id()},new double[]{10,1});
  String orderId=readyOrder(a.customers().getFirst(),a.restaurants().getFirst());
  dispatch.expireAndRetry();
  dispatch.expireAndRetry();
  var active=offers.findByRiderIdAndStatus(UUID.fromString(nearest.id()),Offer.Status.PENDING);
  assertEquals(1,active.size());assertEquals(orderId,active.getFirst().getOrder().getId().toString());
  var visibleOffers=get("/api/riders/"+nearest.id()+"/offers",nearest.token(),Map.class);
  assertEquals(HttpStatus.OK,visibleOffers.getStatusCode());
  var offered=(Map)((List)visibleOffers.getBody().get("offers")).getFirst();
  assertTrue(offered.containsKey("offer_id"));assertEquals(orderId,offered.get("order_id"));
  var offer=active.getFirst();offer.setExpiresAt(Instant.now().minusSeconds(1));offers.saveAndFlush(offer);
  var expired=post("/api/riders/"+nearest.id()+"/offers/"+offer.getId()+"/accept",Map.of(),nearest.token(),Map.class);
  assertEquals(HttpStatus.CONFLICT,expired.getStatusCode());
 }

 @Test void concurrentRidersCannotAcceptOneOfferAndCapacityIsAtomic(){
  var a=actors(2,1,3,2);var first=a.riders().getFirst();var other=a.riders().get(1);
  setGeoOrder(first.id(),other.id());
  String orderOne=readyOrder(a.customers().get(0),a.restaurants().getFirst());
  String orderTwo=readyOrder(a.customers().get(1),a.restaurants().getFirst());
  String orderThree=readyOrder(a.customers().get(2),a.restaurants().getFirst());
  dispatch.expireAndRetry();
  var firstRiderOffers=offers.findByRiderIdAndStatus(UUID.fromString(first.id()),Offer.Status.PENDING);
  var offerOne=firstRiderOffers.stream().filter(o->o.getOrder().getId().toString().equals(orderOne)).findFirst().orElseThrow();
  var orderTwoOffer=offers.findByRiderIdAndStatus(UUID.fromString(first.id()),Offer.Status.PENDING).stream()
    .filter(o->o.getOrder().getId().toString().equals(orderTwo)).findFirst().orElseThrow();
  var pool=Executors.newFixedThreadPool(2);
  try{
   var acceptOwner=pool.submit(()->post("/api/riders/"+first.id()+"/offers/"+offerOne.getId()+"/accept",Map.of(),first.token(),Map.class));
   var acceptOther=pool.submit(()->post("/api/riders/"+other.id()+"/offers/"+offerOne.getId()+"/accept",Map.of(),other.token(),Map.class));
   int accepted=(acceptOwner.get(10,TimeUnit.SECONDS).getStatusCode().is2xxSuccessful()?1:0)+
     (acceptOther.get(10,TimeUnit.SECONDS).getStatusCode().is2xxSuccessful()?1:0);
   assertEquals(1,accepted);
   var orderThreeOffer=offers.findByRiderIdAndStatus(UUID.fromString(first.id()),Offer.Status.PENDING).stream()
     .filter(o->o.getOrder().getId().toString().equals(orderThree)).findFirst().orElseThrow();
   var acceptTwo=pool.submit(()->post("/api/riders/"+first.id()+"/offers/"+orderTwoOffer.getId()+"/accept",Map.of(),first.token(),Map.class));
   var acceptThree=pool.submit(()->post("/api/riders/"+first.id()+"/offers/"+orderThreeOffer.getId()+"/accept",Map.of(),first.token(),Map.class));
   var r2=acceptTwo.get(10,TimeUnit.SECONDS);var r3=acceptThree.get(10,TimeUnit.SECONDS);
   assertTrue(r2.getStatusCode().is2xxSuccessful()^r3.getStatusCode().is2xxSuccessful(),
     "capacity race results: "+r2.getStatusCode()+" "+r2.getBody()+"; "+r3.getStatusCode()+" "+r3.getBody());
  }catch(Exception e){throw new AssertionError(e);}finally{pool.shutdownNow();}
  assertEquals(1,orders.findById(UUID.fromString(orderOne)).orElseThrow().getRider()==null?0:1);
  assertTrue(riders.findById(UUID.fromString(first.id())).orElseThrow().getActiveOrders()<=2);
 }

 @Test void supportAnswersOnlyFromPersistedOrderData(){
  var a=actors(1,1,1,2);String orderId=createOrder(a.customers().getFirst(),a.restaurants().getFirst());
  var answer=post("/api/support/ask",Map.of("question","Where is my order?","orderId",orderId),a.customers().getFirst().token(),Map.class);
  assertEquals(HttpStatus.OK,answer.getStatusCode());
  assertTrue(((String)answer.getBody().get("answer")).contains("PLACED"));
  assertFalse(((String)answer.getBody().get("answer")).contains("latitude"));
  var unavailable=post("/api/support/ask",Map.of("question","Why is my order late?","orderId",UUID.randomUUID().toString()),a.customers().getFirst().token(),Map.class);
  assertTrue(((String)unavailable.getBody().get("answer")).contains("unavailable"));
  var delay=post("/api/support/ask",Map.of("question","Why is my order late?","orderId",orderId),a.customers().getFirst().token(),Map.class);
  assertEquals("PAYMENT_DELAY",delay.getBody().get("classification"));
 }

 private ApiDtos.EvalResponse actors(int riderCount,int restaurantCount,int customerCount,int capacity){
  var request=Map.of("riders",riderCount,"restaurants",restaurantCount,"customers",customerCount,"rider_capacity",capacity,
    "near",Map.of("lat",23.2599,"lng",77.4126));
  var response=rest.postForEntity("/api/eval/actors",request,ApiDtos.EvalResponse.class);
  assertEquals(HttpStatus.OK,response.getStatusCode());return response.getBody();
 }
 private String createOrder(ApiDtos.EvalActor customer,ApiDtos.EvalActor restaurant){
  var headers=new HttpHeaders();headers.set("Idempotency-Key",UUID.randomUUID().toString());
  var created=post("/api/orders",Map.of("restaurantId",restaurant.id(),"total",250.00),customer.token(),Map.class,headers);
  assertEquals(HttpStatus.CREATED,created.getStatusCode());return (String)created.getBody().get("id");
 }
 private String readyOrder(ApiDtos.EvalActor customer,ApiDtos.EvalActor restaurant){
  String id=createOrder(customer,restaurant);
  String body=paymentBody("payment-"+UUID.randomUUID(),id,"250.00");
  assertEquals(HttpStatus.OK,webhook(body,signature(body)).getStatusCode());
  assertEquals(HttpStatus.OK,post("/api/orders/"+id+"/status",Map.of("status","READY"),restaurant.token(),Map.class).getStatusCode());
  return id;
 }
 private void setGeoOrder(String... riderIds){
  var results=new ArrayList<GeoResult<GeoLocation<String>>>();
  for(int i=0;i<riderIds.length;i++)results.add(new GeoResult<>(new GeoLocation<>(riderIds[i],new Point(77.4126+i*0.01,23.2599)),new Distance(i+1,Metrics.KILOMETERS)));
  when(geo.radius(eq("riders:geo"),any(Circle.class))).thenReturn(new GeoResults<>(results));
 }
 private void setGeoDistances(String[] riderIds,double[] distances){
  var results=new ArrayList<GeoResult<GeoLocation<String>>>();
  for(int i=0;i<riderIds.length;i++)results.add(new GeoResult<>(new GeoLocation<>(riderIds[i],new Point(77.4126+i*0.01,23.2599)),new Distance(distances[i],Metrics.KILOMETERS)));
  when(geo.radius(eq("riders:geo"),any(Circle.class))).thenReturn(new GeoResults<>(results));
 }
 private ResponseEntity<Map> get(String path,String token,Class<Map> type){return rest.exchange(path,HttpMethod.GET,request(null,token,new HttpHeaders()),type);}
 private ResponseEntity<Map> post(String path,Object body,String token,Class<Map> type){return post(path,body,token,type,new HttpHeaders());}
 private ResponseEntity<Map> post(String path,Object body,String token,Class<Map> type,HttpHeaders extra){
  return rest.exchange(path,HttpMethod.POST,request(body,token,extra),type);
 }
 private HttpEntity<Object> request(Object body,String token,HttpHeaders extra){
  var headers=new HttpHeaders();headers.putAll(extra);headers.setContentType(MediaType.APPLICATION_JSON);headers.setBearerAuth(token);
  return new HttpEntity<>(body,headers);
 }
 private ResponseEntity<Map> webhook(String body,String signature){
  var headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.set("X-Signature",signature);
  return rest.exchange("/api/payments/webhook",HttpMethod.POST,new HttpEntity<>(body,headers),Map.class);
 }
 private String paymentBody(String event,String orderId,String amount){
  return "{\"id\":\""+event+"\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""+orderId+"\",\"amount\":"+amount+"}}";
 }
 private String signature(String raw){
  try{
   String timestamp=String.valueOf(Instant.now().getEpochSecond());
   Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(TEST_WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
   byte[] digest=mac.doFinal((timestamp+"."+raw).getBytes(StandardCharsets.UTF_8));return "t="+timestamp+",v1="+HexFormat.of().formatHex(digest);
  }catch(Exception e){throw new AssertionError(e);}
 }
 private String subject(String token){
  return new JwtService(TEST_JWT_SECRET).parse(token).getSubject();
 }
 private String readFirstSseEvent(String path,String token)throws Exception{
  URL url=new URL(rest.getRootUri()+path);HttpURLConnection connection=(HttpURLConnection)url.openConnection();
  connection.setRequestProperty("Authorization","Bearer "+token);connection.setRequestProperty("Accept","text/event-stream");
  connection.setConnectTimeout(3000);connection.setReadTimeout(5000);
  try{
   assertEquals(200,connection.getResponseCode());
   var reader=new BufferedReader(new InputStreamReader(connection.getInputStream(),StandardCharsets.UTF_8));
   String event=reader.readLine();String data=reader.readLine();
   assertTrue(event.startsWith("event:tracking"));assertTrue(data.startsWith("data:"));
   return data;
  }finally{connection.disconnect();}
 }
}
