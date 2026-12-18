package com.certichain;
import jakarta.persistence.*; import java.time.LocalDate;
@Entity @Table(name="certificates") public class Certificate {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,unique=true) public String publicId;
 @Column(nullable=false) public String recipient;
 @Column(nullable=false) public String course;
 @Column(nullable=false) public LocalDate issueDate;
 public LocalDate expiryDate;
 @Column(nullable=false) public String issuer;
 @Column(nullable=false) public String status="VALID";
 public String revokeReason;
 public String replacesPublicId;
 @Column(nullable=false) public String integrityHash;
}
