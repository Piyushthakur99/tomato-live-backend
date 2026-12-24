package com.tomato.live;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="order_audits", indexes=@Index(name="idx_audit_order", columnList="order_id"))
public class OrderAudit {
 @Id @GeneratedValue private UUID id;
 @ManyToOne(optional=false) private OrderEntity order;
 @ManyToOne(optional=false) private UserAccount actor;
 @Column(nullable=false) private String action;
 @Column(nullable=false) private String reason;
 @Column(nullable=false) private Instant createdAt=Instant.now();
 public UUID getId(){return id;}
 public OrderEntity getOrder(){return order;} public void setOrder(OrderEntity v){order=v;}
 public UserAccount getActor(){return actor;} public void setActor(UserAccount v){actor=v;}
 public String getAction(){return action;} public void setAction(String v){action=v;}
 public String getReason(){return reason;} public void setReason(String v){reason=v;}
 public Instant getCreatedAt(){return createdAt;}
}
