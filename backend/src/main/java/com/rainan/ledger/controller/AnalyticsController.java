package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.service.AnalyticsService;
import com.rainan.ledger.vo.CategoryRankingVO;
import com.rainan.ledger.vo.DailyAmountVO;
import com.rainan.ledger.vo.HeatmapVO;
import com.rainan.ledger.vo.MonthlyComparisonVO;
import com.rainan.ledger.vo.MonthlyInsightsVO;
import com.rainan.ledger.vo.MonthlyOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/overview")
    public Result<MonthlyOverviewVO> overview(@RequestParam String month) {
        return Result.success(analyticsService.overview(month));
    }

    @GetMapping("/category-ranking")
    public Result<List<CategoryRankingVO>> categoryRanking(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.success(analyticsService.categoryRanking(startDate, endDate));
    }

    @GetMapping("/heatmap")
    public Result<HeatmapVO> heatmap(@RequestParam String month) {
        return Result.success(analyticsService.heatmap(month));
    }

    @GetMapping("/daily-trend")
    public Result<List<DailyAmountVO>> dailyTrend(@RequestParam String month) {
        return Result.success(analyticsService.dailyTrend(month));
    }

    @GetMapping("/monthly-comparison")
    public Result<List<MonthlyComparisonVO>> monthlyComparison(
            @RequestParam(required = false, defaultValue = "6") Integer months) {
        return Result.success(analyticsService.monthlyComparison(months));
    }

    @GetMapping("/insights")
    public Result<MonthlyInsightsVO> insights(@RequestParam String month) {
        return Result.success(analyticsService.insights(month));
    }
}
