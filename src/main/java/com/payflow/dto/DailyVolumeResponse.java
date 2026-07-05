package com.payflow.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyVolumeResponse(
        LocalDate date,
        BigDecimal totalVolume
) {
}
