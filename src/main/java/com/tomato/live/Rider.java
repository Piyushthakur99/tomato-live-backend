package com.tomato.live;
import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="riders")
public class Rider {
 @Id @GeneratedValue private UUID id;
 @OneToOne(optional=false) private UserAccount user;
 @Column(nullable=false) private int capacity=2;
 @Column(nullable=false) private int activeOrders;
 private boolean available=true;
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public UserAccount getUser(){return user;} public void setUser(UserAccount user){this.user=user;}
 public int getCapacity(){return capacity;} public void setCapacity(int capacity){this.capacity=capacity;}
 public int getActiveOrders(){return activeOrders;} public void setActiveOrders(int v){activeOrders=v;}
 public boolean isAvailable(){return available;} public void setAvailable(boolean available){this.available=available;}
}
