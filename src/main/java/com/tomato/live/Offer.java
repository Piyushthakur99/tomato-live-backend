package com.tomato.live;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="offers", indexes=@Index(name="idx_offer_rider_expiry",columnList="rider_id,expiresAt,status"))
public class Offer {
 public enum Status { PENDING, ACCEPTED, REJECTED, EXPIRED }
 @Id @GeneratedValue private UUID id;
 @ManyToOne(optional=false) private OrderEntity order;
 @ManyToOne(optional=false) private Rider rider;
 @Enumerated(EnumType.STRING) private Status status=Status.PENDING;
 @Column(nullable=false) private Instant expiresAt;
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public OrderEntity getOrder(){return order;} public void setOrder(OrderEntity v){order=v;}
 public Rider getRider(){return rider;} public void setRider(Rider v){rider=v;}
 public Status getStatus(){return status;} public void setStatus(Status v){status=v;}
 public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant v){expiresAt=v;}
}
