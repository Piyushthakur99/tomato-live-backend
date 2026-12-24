package com.tomato.live;
import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="customers")
public class Customer {
 @Id @GeneratedValue private UUID id;
 @OneToOne(optional=false) private UserAccount user;
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public UserAccount getUser(){return user;} public void setUser(UserAccount user){this.user=user;}
}
