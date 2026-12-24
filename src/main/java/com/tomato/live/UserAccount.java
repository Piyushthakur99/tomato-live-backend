package com.tomato.live;

import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="users")
public class UserAccount {
  @Id @GeneratedValue private UUID id;
  @Column(unique=true,nullable=false) private String email;
  @Column(nullable=false) private String passwordHash;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Role role;
  public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
  public String getEmail(){return email;} public void setEmail(String email){this.email=email;}
  public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
  public Role getRole(){return role;} public void setRole(Role role){this.role=role;}
  enum Role { CUSTOMER, RESTAURANT, RIDER, ADMIN }
}
