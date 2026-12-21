package com.carddemo.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public static final String SESSION_HEADER = "X-CardDemo-Session";

    public record SignonRequest(String userId, String password) {
    }

    private final SignonService signonService;

    public AuthController(SignonService signonService) {
        this.signonService = signonService;
    }

    @PostMapping("/signon")
    public ResponseEntity<SignonService.SignonResult> signon(
            @RequestBody SignonRequest request,
            HttpServletRequest servletRequest) {
        String clientKey = servletRequest == null ? "unknown" : servletRequest.getRemoteAddr();
        SignonService.SignonResult result = signonService.signon(
                request == null ? null : request.userId(),
                request == null ? null : request.password(),
                clientKey);
        if (!result.authenticated()) {
            HttpStatus status;
            if (SignonService.MSG_ENTER_USER_ID.equals(result.message())
                    || SignonService.MSG_ENTER_PASSWORD.equals(result.message())) {
                status = HttpStatus.BAD_REQUEST;
            } else if (SignonService.MSG_TOO_MANY_ATTEMPTS.equals(result.message())) {
                status = HttpStatus.TOO_MANY_REQUESTS;
            } else {
                status = HttpStatus.UNAUTHORIZED;
            }
            return ResponseEntity.status(status).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/signoff")
    public ResponseEntity<Map<String, String>> signoff(
            @RequestHeader(name = SESSION_HEADER, required = false) String token) {
        String message = signonService.signoff(token);
        return ResponseEntity.ok(Map.of("message", message));
    }
}
