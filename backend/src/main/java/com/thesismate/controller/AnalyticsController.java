package com.thesismate.controller;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.thesismate.dto.AnalyticsDtos.AnalyticsView;
import com.thesismate.service.AnalyticsPdfWriter;
import com.thesismate.service.AnalyticsService;

/** F20: coordination analytics and their PDF. SecurityConfig limits /api/coordinator/** to the coordinator. */
@RestController
@RequestMapping("/api/coordinator/analytics")
public class AnalyticsController {

    private final AnalyticsService service;
    private final AnalyticsPdfWriter pdfWriter;

    public AnalyticsController(AnalyticsService service, AnalyticsPdfWriter pdfWriter) {
        this.service = service;
        this.pdfWriter = pdfWriter;
    }

    @GetMapping("/semesters")
    public List<String> semesters() {
        return service.semesters();
    }

    @GetMapping
    public AnalyticsView analytics(@RequestParam String semester) {
        return service.analytics(semester);
    }

    @GetMapping("/pdf")
    public ResponseEntity<byte[]> pdf(@RequestParam String semester) {
        AnalyticsView view = service.analytics(semester);
        String name = "thesismate-" + view.semester().toLowerCase().replaceAll("[^a-z0-9]+", "-") + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(pdfWriter.write(view));
    }
}
