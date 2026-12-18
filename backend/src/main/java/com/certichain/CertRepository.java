package com.certichain; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface CertRepository extends JpaRepository<Certificate,Long>{ Optional<Certificate> findByPublicId(String id); }
