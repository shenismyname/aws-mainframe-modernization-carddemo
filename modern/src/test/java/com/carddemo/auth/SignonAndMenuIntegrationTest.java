package com.carddemo.auth;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.menu.MenuOption;
import com.carddemo.menu.MenuService;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SignonAndMenuIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private SignonService signonService;

    @Autowired
    private MenuService menuService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void loadSeed() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void signonMatchesCosgn00cValidationAndRouting() {
        assertThat(signonService.signon("", "PASSWORD").message())
                .isEqualTo(SignonService.MSG_ENTER_USER_ID);
        assertThat(signonService.signon("ADMIN001", "").message())
                .isEqualTo(SignonService.MSG_ENTER_PASSWORD);
        assertThat(signonService.signon("NOUSER01", "PASSWORD").message())
                .isEqualTo(SignonService.MSG_USER_NOT_FOUND);
        assertThat(signonService.signon("ADMIN001", "WRONGPWD").message())
                .isEqualTo(SignonService.MSG_WRONG_PASSWORD);

        // Case-insensitive uppercase normalization + Admin routing to COADM01C / CA00
        SignonService.SignonResult adminSignon = signonService.signon("admin001", "password");
        assertThat(adminSignon.authenticated()).isTrue();
        assertThat(adminSignon.targetProgram()).isEqualTo("COADM01C");
        assertThat(adminSignon.targetTranId()).isEqualTo("CA00");
        assertThat(adminSignon.session().isAdmin()).isTrue();

        // Regular user routing to COMEN01C / CM00
        SignonService.SignonResult userSignon = signonService.signon("user0001", "password");
        assertThat(userSignon.authenticated()).isTrue();
        assertThat(userSignon.targetProgram()).isEqualTo("COMEN01C");
        assertThat(userSignon.targetTranId()).isEqualTo("CM00");
        assertThat(userSignon.session().isRegularUser()).isTrue();
    }

    @Test
    void mainAndAdminMenusRespectFeatureFlagsAndRoleChecks() throws Exception {
        SignonService.SignonResult userSignon = signonService.signon("USER0001", "PASSWORD");
        SignonService.SignonResult adminSignon = signonService.signon("ADMIN001", "PASSWORD");

        List<MenuOption> mainOptions = menuService.getMainMenuOptions();
        assertThat(mainOptions).hasSize(11);
        assertThat(mainOptions.get(10).programName()).isEqualTo("COPAUS0C");
        assertThat(mainOptions.get(10).installed()).isFalse();

        // Valid main menu selection
        MenuService.MenuSelectionResult acctView = menuService.selectMainMenuOption(userSignon.session(), "1");
        assertThat(acctView.accepted()).isTrue();
        assertThat(acctView.targetProgram()).isEqualTo("COACTVWC");

        // Feature-flagged optional module #11
        MenuService.MenuSelectionResult pendingAuth = menuService.selectMainMenuOption(userSignon.session(), "11");
        assertThat(pendingAuth.accepted()).isFalse();
        assertThat(pendingAuth.message()).isEqualTo("This option Pending Authorization View is not installed...");

        // Out-of-range option
        assertThat(menuService.selectMainMenuOption(userSignon.session(), "99").message())
                .isEqualTo(MenuService.MSG_INVALID_OPTION);

        // Admin menu options & feature-flagged DB2 options #5 and #6
        assertThat(menuService.selectAdminMenuOption(adminSignon.session(), "1").targetProgram())
                .isEqualTo("COUSR00C");
        assertThat(menuService.selectAdminMenuOption(adminSignon.session(), "5").accepted()).isFalse();
        assertThat(menuService.selectAdminMenuOption(adminSignon.session(), "5").message())
                .isEqualTo("This option is not installed ...");

        // HTTP endpoint verification: unauthenticated -> 401, regular user on admin menu -> 403
        mockMvc.perform(get("/api/menus/main"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/menus/admin")
                        .header(AuthController.SESSION_HEADER, userSignon.session().sessionToken()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/signon")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"admin001\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.targetProgram").value("COADM01C"));
    }
}
