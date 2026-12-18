package com.certichain;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="audit_events") public class Audit { @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id; public String certificateId; public String action; public String actor; @Column(length=1000) public String detail; public Instant createdAt=Instant.now(); public String previousHash; public String eventHash; }
