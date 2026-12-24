package com.tomato.live;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TrackingService {
 private final Map<UUID,Set<SseEmitter>> emitters=new ConcurrentHashMap<>();
 private final double speed;
 private final StringRedisTemplate redis;
 TrackingService(@Value("${app.eta-speed-kmph:25}") double speed,StringRedisTemplate redis){this.speed=speed;this.redis=redis;}
 public SseEmitter subscribe(UUID orderId){
  var emitter=new SseEmitter(5*60*1000L);
  emitters.computeIfAbsent(orderId,k->ConcurrentHashMap.newKeySet()).add(emitter);
  emitter.onCompletion(()->emitters.getOrDefault(orderId,Set.of()).remove(emitter));
  emitter.onTimeout(()->emitters.getOrDefault(orderId,Set.of()).remove(emitter));
  return emitter;
 }
 public void send(OrderEntity order){
  var set=emitters.get(order.getId());if(set==null)return;
  String riderId=order.getRider()==null?null:order.getRider().getId().toString();
  Double lat=null,lng=null;
  if(riderId!=null){
   var latitude=redis.opsForValue().get("rider:"+riderId+":lat");
   var longitude=redis.opsForValue().get("rider:"+riderId+":lng");
   if(latitude!=null&&longitude!=null){lat=Double.valueOf(latitude);lng=Double.valueOf(longitude);}
  }
  double distanceKm=lat==null||lng==null?0:haversineKm(lat,lng,order.getDestinationLat(),order.getDestinationLng());
  int eta=(int)Math.ceil(distanceKm/Math.max(speed,1)*60);
  var view=new ApiDtos.TrackView(order.getId().toString(),order.getStatus().name(),riderId,lat,lng,eta,Instant.now().toString());
  for(var e:new ArrayList<>(set)){try{e.send(SseEmitter.event().name("tracking").data(view));}catch(Exception ex){set.remove(e);}}
 }
 public void complete(UUID orderId){
  var set=emitters.remove(orderId);
  if(set!=null)for(var emitter:set)emitter.complete();
 }
 @Scheduled(fixedDelay=20000)
 public void keepAlive(){
  for(var set:emitters.values())for(var emitter:new ArrayList<>(set)){
   try{emitter.send(SseEmitter.event().comment("keep-alive"));}
   catch(Exception e){set.remove(emitter);}
  }
 }
 private double haversineKm(double lat1,double lon1,double lat2,double lon2){
  double dLat=Math.toRadians(lat2-lat1),dLon=Math.toRadians(lon2-lon1);
  double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLon/2)*Math.sin(dLon/2);
  return 6371*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));
 }
}
