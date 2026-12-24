package com.tomato.live;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="orders", indexes={
 @Index(name="idx_order_customer", columnList="customer_id"),
 @Index(name="idx_order_status", columnList="status"),
 @Index(name="idx_order_rider", columnList="rider_id")})
public class OrderEntity {
 public enum Status { PLACED, ACCEPTED, READY, PICKED_UP, DELIVERED, CANCELLED, REJECTED }
 @Id @GeneratedValue private UUID id;
 @ManyToOne(optional=false) private Customer customer;
 @ManyToOne(optional=false) private Restaurant restaurant;
 @ManyToOne private Rider rider;
 @Column(nullable=false,precision=12,scale=2) private BigDecimal total;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private Status status=Status.PLACED;
 @Column(unique=true) private String idempotencyKey;
 private boolean paymentVerified;
 private Instant createdAt=Instant.now();
 private Instant updatedAt=Instant.now();
 @Column(nullable=false) private int dispatchAttempts;
 private Instant nextDispatchAt;
 private double destinationLat=23.2599;
 private double destinationLng=77.4126;
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public Customer getCustomer(){return customer;} public void setCustomer(Customer v){customer=v;}
 public Restaurant getRestaurant(){return restaurant;} public void setRestaurant(Restaurant v){restaurant=v;}
 public Rider getRider(){return rider;} public void setRider(Rider v){rider=v;}
 public BigDecimal getTotal(){return total;} public void setTotal(BigDecimal v){total=v;}
 public Status getStatus(){return status;} public void setStatus(Status v){status=v;updatedAt=Instant.now();}
 public String getIdempotencyKey(){return idempotencyKey;} public void setIdempotencyKey(String v){idempotencyKey=v;}
 public boolean isPaymentVerified(){return paymentVerified;} public void setPaymentVerified(boolean v){paymentVerified=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
 public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant v){updatedAt=v;}
 public int getDispatchAttempts(){return dispatchAttempts;} public void setDispatchAttempts(int v){dispatchAttempts=v;}
 public Instant getNextDispatchAt(){return nextDispatchAt;} public void setNextDispatchAt(Instant v){nextDispatchAt=v;}
 public double getDestinationLat(){return destinationLat;} public void setDestinationLat(double v){destinationLat=v;}
 public double getDestinationLng(){return destinationLng;} public void setDestinationLng(double v){destinationLng=v;}
}
