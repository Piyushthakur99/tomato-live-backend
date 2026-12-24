package com.tomato.live;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="payment_events")
public class PaymentEvent {
 @Id @GeneratedValue private UUID id;
 @Column(unique=true,nullable=false) private String eventId;
 private Instant processedAt=Instant.now();
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public String getEventId(){return eventId;} public void setEventId(String v){eventId=v;}
 public Instant getProcessedAt(){return processedAt;} public void setProcessedAt(Instant v){processedAt=v;}
}
