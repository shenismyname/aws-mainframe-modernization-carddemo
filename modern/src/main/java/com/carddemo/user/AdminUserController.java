package com.carddemo.user;

import com.carddemo.auth.AuthController;
import com.carddemo.auth.SessionContext;
import com.carddemo.auth.SessionStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    public record UserPayload(
            String userId,
            String firstName,
            String lastName,
            String password,
            String userType) {
    }

    private final SessionStore sessionStore;
    private final AdminUserService adminUserService;

    public AdminUserController(SessionStore sessionStore, AdminUserService adminUserService) {
        this.sessionStore = sessionStore;
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ResponseEntity<AdminUserService.UserListPage> listUsers(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestParam(name = "startUserId", required = false) String startUserId,
            @RequestParam(name = "page", defaultValue = "1") int page) {
        HttpStatus authError = checkAdmin(token);
        if (authError != null) {
            return ResponseEntity.status(authError).build();
        }
        return ResponseEntity.ok(adminUserService.listUsers(startUserId, page));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<AdminUserService.UserSummary> getUser(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String userId) {
        HttpStatus authError = checkAdmin(token);
        if (authError != null) {
            return ResponseEntity.status(authError).build();
        }
        return adminUserService.getUser(userId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<AdminUserService.UserMutationResult> addUser(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestBody UserPayload payload) {
        HttpStatus authError = checkAdmin(token);
        if (authError != null) {
            return ResponseEntity.status(authError).build();
        }
        AdminUserService.UserMutationResult result = adminUserService.addUser(
                payload.userId(), payload.firstName(), payload.lastName(), payload.password(), payload.userType());
        return ResponseEntity.status(result.httpStatus()).body(result);
    }

    @PutMapping("/{userId}")
    public ResponseEntity<AdminUserService.UserMutationResult> updateUser(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String userId,
            @RequestBody UserPayload payload) {
        HttpStatus authError = checkAdmin(token);
        if (authError != null) {
            return ResponseEntity.status(authError).build();
        }
        AdminUserService.UserMutationResult result = adminUserService.updateUser(
                userId, payload.firstName(), payload.lastName(), payload.password(), payload.userType());
        return ResponseEntity.status(result.httpStatus()).body(result);
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<AdminUserService.UserMutationResult> deleteUser(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @PathVariable String userId) {
        HttpStatus authError = checkAdmin(token);
        if (authError != null) {
            return ResponseEntity.status(authError).build();
        }
        AdminUserService.UserMutationResult result = adminUserService.deleteUser(userId);
        return ResponseEntity.status(result.httpStatus()).body(result);
    }

    private HttpStatus checkAdmin(String token) {
        Optional<SessionContext> session = sessionStore.find(token);
        if (session.isEmpty()) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (!session.get().isAdmin()) {
            return HttpStatus.FORBIDDEN;
        }
        return null;
    }
}
