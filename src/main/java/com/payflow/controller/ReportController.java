package com.payflow.controller;

import com.payflow.dto.DailyVolumeResponse;
import com.payflow.dto.TopAccountResponse;
import com.payflow.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/daily-volume")
    public List<DailyVolumeResponse> dailyVolume(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return reportService.dailyVolume(from, to);
    }

    @GetMapping("/top-accounts")
    public List<TopAccountResponse> topAccounts(@RequestParam(defaultValue = "10") int limit) {
        return reportService.topAccounts(limit);
    }
}
