package com.carddemo.transaction;

import com.carddemo.auth.AuthController;
import com.carddemo.auth.SessionStore;
import com.carddemo.domain.Transaction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TransactionController {

    public record BillPayRequest(Long acctId, boolean confirm) {
    }

    private final SessionStore sessionStore;
    private final TransactionService transactionService;

    public TransactionController(SessionStore sessionStore, TransactionService transactionService) {
        this.sessionStore = sessionStore;
        this.transactionService = transactionService;
    }

    @GetMapping("/transactions")
    public ResponseEntity<TransactionService.TransactionListPage> listTransactions(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestParam(name = "startTranId", required = false) String startTranId,
            @RequestParam(name = "page", defaultValue = "1") int page) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(transactionService.listTransactions(startTranId, page));
    }

    @GetMapping("/transactions/{tranId}")
    public ResponseEntity<Transaction> getTransaction(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String tranId) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return transactionService.getTransaction(tranId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/transactions")
    public ResponseEntity<TransactionService.TransactionResult> addTransaction(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestBody TransactionService.AddTransactionRequest request) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        TransactionService.TransactionResult result = transactionService.addTransaction(request);
        return ResponseEntity.status(result.httpStatus()).body(result);
    }

    @PostMapping("/billpay")
    public ResponseEntity<TransactionService.BillPayResult> payBill(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestBody BillPayRequest request) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        TransactionService.BillPayResult result = transactionService.payBill(
                request == null ? null : request.acctId(),
                request != null && request.confirm());
        return ResponseEntity.status(result.httpStatus()).body(result);
    }
}
