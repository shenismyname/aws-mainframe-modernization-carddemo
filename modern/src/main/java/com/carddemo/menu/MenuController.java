package com.carddemo.menu;

import com.carddemo.auth.AuthController;
import com.carddemo.auth.SessionContext;
import com.carddemo.auth.SessionStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/menus")
public class MenuController {

    public record SelectOptionRequest(String option) {
    }

    private final SessionStore sessionStore;
    private final MenuService menuService;

    public MenuController(SessionStore sessionStore, MenuService menuService) {
        this.sessionStore = sessionStore;
        this.menuService = menuService;
    }

    @GetMapping("/main")
    public ResponseEntity<List<MenuOption>> mainMenu(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token) {
        if (sessionStore.find(token).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(menuService.getMainMenuOptions());
    }

    @PostMapping("/main/select")
    public ResponseEntity<MenuService.MenuSelectionResult> selectMainOption(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestBody SelectOptionRequest request) {
        Optional<SessionContext> session = sessionStore.find(token);
        if (session.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        MenuService.MenuSelectionResult result = menuService.selectMainMenuOption(
                session.get(), request == null ? null : request.option());
        return result.accepted()
                ? ResponseEntity.ok(result)
                : ResponseEntity.badRequest().body(result);
    }

    @GetMapping("/admin")
    public ResponseEntity<List<MenuOption>> adminMenu(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token) {
        Optional<SessionContext> session = sessionStore.find(token);
        if (session.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!session.get().isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(menuService.getAdminMenuOptions());
    }

    @PostMapping("/admin/select")
    public ResponseEntity<MenuService.MenuSelectionResult> selectAdminOption(
            @RequestHeader(name = AuthController.SESSION_HEADER, required = false) String token,
            @RequestBody SelectOptionRequest request) {
        Optional<SessionContext> session = sessionStore.find(token);
        if (session.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!session.get().isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(MenuService.MenuSelectionResult.rejected(MenuService.MSG_ADMIN_ONLY));
        }
        MenuService.MenuSelectionResult result = menuService.selectAdminMenuOption(
                session.get(), request == null ? null : request.option());
        return result.accepted()
                ? ResponseEntity.ok(result)
                : ResponseEntity.badRequest().body(result);
    }
}
