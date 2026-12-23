package com.teamwell.backend.accesslog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthDataAccessLogRepository extends JpaRepository<HealthDataAccessLog, Long> {
}
