package com.tomato.live;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TrackingService {
 private final Map<UUID,Set<SseEmitter>> emitters=new ConcurrentHashMap<>();
 private final double speed;
 TrackingService(@Value("${app.eta-speed-kmph:25}") double speed){this.speed=speed;}
 public SseEmitter subscribe(UUID orderId){
  var emitter=new SseEmitter(5*60*1000L);
  emitters.computeIfAbsent(orderId,k->ConcurrentHashMap.newKeySet()).add(emitter);
  emitter.onCompletion(()->emitters.getOrDefault(orderId,Set.of()).remove(emitter));
  emitter.onTimeout(()->emitters.getOrDefault(orderId,Set.of()).remove(emitter));
  return emitter;
 }
 public void send(OrderEntity order,Double lat,Double lng,String riderId){
  var set=emitters.get(order.getId());if(set==null)return;
  double latKm=lat==null?0:lat-order.getDestinationLat();
  double lngKm=lng==null?0:lng-order.getDestinationLng();
  double distanceKm=Math.sqrt(latKm*latKm+lngKm*lngKm)*111;
  int eta=(int)Math.ceil(distanceKm/Math.max(speed,1)*60);
  var view=new ApiDtos.TrackView(order.getId().toString(),order.getStatus().name(),riderId,lat,lng,eta,Instant.now().toString());
  for(var e:new ArrayList<>(set)){try{e.send(SseEmitter.event().name("tracking").data(view));}catch(Exception ex){set.remove(e);}}
 }
}
