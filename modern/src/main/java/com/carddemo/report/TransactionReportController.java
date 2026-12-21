package com.carddemo.report;

import com.carddemo.auth.SessionContext;
import com.carddemo.auth.SessionStore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class TransactionReportController {

    private final SessionStore sessionStore;
    private final TransactionReportService reportService;

    public TransactionReportController(
            SessionStore sessionStore,
            TransactionReportService reportService) {
        this.sessionStore = sessionStore;
        this.reportService = reportService;
    }

    @PostMapping("/transactions")
    public ResponseEntity<?> requestTransactionReport(
            @RequestHeader(value = "X-CardDemo-Session", required = false) String token,
            @RequestBody TransactionReportService.ReportRequest request) {
        SessionContext session = sessionStore.find(token).orElse(null);
        if (session == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Session expired or invalid."));
        }
        TransactionReportService.TransactionReportResult result =
                reportService.requestReport(request, LocalDate.now());
        return ResponseEntity.status(result.httpStatus()).body(result);
    }
}
