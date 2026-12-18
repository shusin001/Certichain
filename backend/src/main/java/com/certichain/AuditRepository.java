package com.certichain; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface AuditRepository extends JpaRepository<Audit,Long>{ List<Audit> findAllByOrderByIdDesc(); }
