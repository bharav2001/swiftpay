package com.swiftpay.analytics.controller;

import com.swiftpay.analytics.model.VolumeMetrics;
import com.swiftpay.analytics.repository.VolumeMetricsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/analytics")
public class AnalyticsController {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsController.class);
    private final VolumeMetricsRepository metricsRepository;

    public AnalyticsController(VolumeMetricsRepository metricsRepository) {
        this.metricsRepository = metricsRepository;
    }

    @GetMapping("/volume")
    public ResponseEntity<List<VolumeMetrics>> getVolumeMetrics() {
        log.info("Request received to fetch real-time payment volume metrics");
        List<VolumeMetrics> metrics = metricsRepository.findAll();
        return ResponseEntity.ok(metrics);
    }
}
