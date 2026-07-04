package com.swiftpay.analytics.repository;

import com.swiftpay.analytics.model.VolumeMetrics;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VolumeMetricsRepository extends JpaRepository<VolumeMetrics, String> {
}
