package com.tomato.live;
import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="restaurants")
public class Restaurant {
 @Id @GeneratedValue private UUID id;
 @OneToOne(optional=false) private UserAccount user;
 private double lat=23.2599;
 private double lng=77.4126;
 public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
 public UserAccount getUser(){return user;} public void setUser(UserAccount user){this.user=user;}
 public double getLat(){return lat;} public void setLat(double lat){this.lat=lat;}
 public double getLng(){return lng;} public void setLng(double lng){this.lng=lng;}
}
