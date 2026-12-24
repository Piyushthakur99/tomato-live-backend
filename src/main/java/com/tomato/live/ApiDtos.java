package com.tomato.live;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.*;

class ApiDtos {
 record RegisterRequest(@Email @NotBlank String email,@NotBlank @Size(min=6,max=100) String password,@NotNull String role){}
 record LoginRequest(@Email @NotBlank String email,@NotBlank String password){}
 record AuthResponse(String token,String id,String role){}
 record ErrorResponse(String timestamp,int status,String error,String message,String path){}
 record CreateOrderRequest(@NotNull UUID restaurantId,@NotNull @DecimalMin("0.01") BigDecimal total,
                           @DecimalMin("-90") @DecimalMax("90") Double destinationLat,
                           @DecimalMin("-180") @DecimalMax("180") Double destinationLng){}
 record StatusRequest(@NotBlank String status){}
 record LocationRequest(@DecimalMin("-90") @DecimalMax("90") double latitude,
                        @DecimalMin("-180") @DecimalMax("180") double longitude,@NotBlank String timestamp){}
 record EvalRequest(@Min(1)@Max(100) int riders,@Min(1)@Max(20) int restaurants,@Min(1)@Max(100) int customers,
                    @NotNull @Valid Near near,@Min(1)@Max(10) Integer rider_capacity){}
 record Near(@DecimalMin("-90")@DecimalMax("90") double lat,@DecimalMin("-180")@DecimalMax("180") double lng){}
 record EvalActor(String id,String token,Integer capacity){}
 record EvalResponse(List<EvalActor> riders,List<EvalActor> restaurants,List<EvalActor> customers){}
 record OrderView(String id,String status,BigDecimal total,String customerId,String restaurantId,String riderId){}
 record OfferView(String offer_id,String order_id){}
 record OffersView(List<OfferView> offers){}
 record TrackView(String orderId,String status,String riderId,Double riderLatitude,Double riderLongitude,
                  Integer etaMinutes,String eventTimestamp){}
 record SupportRequest(@NotBlank String question,UUID orderId){}
 record SupportResponse(String answer,String classification,String orderId){}
 record PaymentWebhook(String id,String type,Map<String,Object> data){}
}
