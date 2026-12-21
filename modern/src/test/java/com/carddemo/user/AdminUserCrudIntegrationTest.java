package com.carddemo.user;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.auth.AuthController;
import com.carddemo.auth.SignonService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminUserCrudIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private SignonService signonService;

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;
    private String regularToken;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
        adminToken = signonService.signon("ADMIN001", "PASSWORD").session().sessionToken();
        regularToken = signonService.signon("USER0001", "PASSWORD").session().sessionToken();
    }

    @Test
    void regularUsersAreForbiddenFromAdminUserEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .header(AuthController.SESSION_HEADER, regularToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUserCrudLifecycleMatchesCousr00cThroughCousr03c() throws Exception {
        // List seeded users (10 records -> fits on page 1)
        AdminUserService.UserListPage page1 = adminUserService.listUsers(null, 1);
        assertThat(page1.users()).hasSize(10);
        assertThat(page1.hasNextPage()).isFalse();

        // Add new user (COUSR01C)
        mockMvc.perform(post("/api/admin/users")
                        .header(AuthController.SESSION_HEADER, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"TESTUSR1\",\"firstName\":\"ALICE\",\"lastName\":\"SMITH\",\"password\":\"SECRET01\",\"userType\":\"U\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("User TESTUSR1 has been added ..."));

        // Duplicate add rejected with COUSR01C message
        mockMvc.perform(post("/api/admin/users")
                        .header(AuthController.SESSION_HEADER, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"TESTUSR1\",\"firstName\":\"ALICE\",\"lastName\":\"SMITH\",\"password\":\"SECRET01\",\"userType\":\"U\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(AdminUserService.MSG_USER_EXISTS));

        // Now 11 users -> page 1 has next page (10 + 1)
        AdminUserService.UserListPage page1AfterAdd = adminUserService.listUsers(null, 1);
        assertThat(page1AfterAdd.users()).hasSize(10);
        assertThat(page1AfterAdd.hasNextPage()).isTrue();

        // Update with no changes rejected with COUSR02C message
        mockMvc.perform(put("/api/admin/users/TESTUSR1")
                        .header(AuthController.SESSION_HEADER, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"ALICE\",\"lastName\":\"SMITH\",\"password\":\"SECRET01\",\"userType\":\"U\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(AdminUserService.MSG_MODIFY_TO_UPDATE));

        // Update with modification succeeds
        mockMvc.perform(put("/api/admin/users/TESTUSR1")
                        .header(AuthController.SESSION_HEADER, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"ALICE\",\"lastName\":\"JONES\",\"password\":\"SECRET01\",\"userType\":\"A\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("User TESTUSR1 has been updated ..."))
                .andExpect(jsonPath("$.user.lastName").value("JONES"));

        // Delete succeeds (COUSR03C)
        mockMvc.perform(delete("/api/admin/users/TESTUSR1")
                        .header(AuthController.SESSION_HEADER, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("User TESTUSR1 has been deleted ..."));

        // Second delete returns 404 with COUSR03C message
        mockMvc.perform(delete("/api/admin/users/TESTUSR1")
                        .header(AuthController.SESSION_HEADER, adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(AdminUserService.MSG_USER_NOT_FOUND));
    }
}
