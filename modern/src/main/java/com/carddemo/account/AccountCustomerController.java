package com.carddemo.account;

import com.carddemo.auth.AuthController;
import com.carddemo.auth.SessionStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/accounts")
public class AccountCustomerController {

    private final SessionStore sessionStore;
    private final AccountCustomerService accountCustomerService;

    public AccountCustomerController(
            SessionStore sessionStore, AccountCustomerService accountCustomerService) {
        this.sessionStore = sessionStore;
        this.accountCustomerService = accountCustomerService;
    }

    @GetMapping("/{acctId}")
    public ResponseEntity<AccountCustomerService.AccountCustomerView> getAccount(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable Long acctId) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return accountCustomerService.getAccountAndCustomer(acctId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{acctId}")
    public ResponseEntity<AccountCustomerService.UpdateResult> updateAccount(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable Long acctId,
            @RequestBody AccountCustomerService.AccountCustomerUpdateRequest request) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        AccountCustomerService.UpdateResult result =
                accountCustomerService.updateAccountAndCustomer(acctId, request, LocalDate.now());
        return ResponseEntity.status(result.httpStatus()).body(result);
    }
}
