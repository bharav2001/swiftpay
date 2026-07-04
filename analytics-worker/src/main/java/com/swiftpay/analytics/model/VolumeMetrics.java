package com.swiftpay.analytics.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "volume_metrics")
public class VolumeMetrics {

    @Id
    @Column(name = "currency", nullable = false)
    private String currency;

    @Column(name = "total_volume", nullable = false, precision = 18, scale = 4)
    private BigDecimal totalVolume;

    @Column(name = "transaction_count", nullable = false)
    private Long transactionCount;

    @Column(name = "last_transaction_at", nullable = false)
    private Instant lastTransactionAt;

    public VolumeMetrics() {}

    public VolumeMetrics(String currency, BigDecimal totalVolume, Long transactionCount, Instant lastTransactionAt) {
        this.currency = currency.toUpperCase();
        this.totalVolume = totalVolume;
        this.transactionCount = transactionCount;
        this.lastTransactionAt = lastTransactionAt;
    }

    // Getters and Setters
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency.toUpperCase(); }

    public BigDecimal getTotalVolume() { return totalVolume; }
    public void setTotalVolume(BigDecimal totalVolume) { this.totalVolume = totalVolume; }

    public Long getTransactionCount() { return transactionCount; }
    public void setTransactionCount(Long transactionCount) { this.transactionCount = transactionCount; }

    public Instant getLastTransactionAt() { return lastTransactionAt; }
    public void setLastTransactionAt(Instant lastTransactionAt) { this.lastTransactionAt = lastTransactionAt; }
}
