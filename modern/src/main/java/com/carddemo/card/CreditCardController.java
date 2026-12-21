package com.carddemo.card;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/cards")
public class CreditCardController {

    private final SessionStore sessionStore;
    private final CreditCardService creditCardService;

    public CreditCardController(SessionStore sessionStore, CreditCardService creditCardService) {
        this.sessionStore = sessionStore;
        this.creditCardService = creditCardService;
    }

    @GetMapping
    public ResponseEntity<?> listCards(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestParam(name = "acctId", required = false) String acctId,
            @RequestParam(name = "cardNum", required = false) String cardNum,
            @RequestParam(name = "page", defaultValue = "1") int page) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            return ResponseEntity.ok(creditCardService.listCards(acctId, cardNum, page));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/{cardNum}")
    public ResponseEntity<CreditCardService.CardView> getCard(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String cardNum) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return creditCardService.getCard(cardNum)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{cardNum}")
    public ResponseEntity<CreditCardService.CardMutationResult> updateCard(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String cardNum,
            @RequestBody CreditCardService.CardUpdateRequest request) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        CreditCardService.CardMutationResult result = creditCardService.updateCard(cardNum, request);
        return ResponseEntity.status(result.httpStatus()).body(result);
    }
}
