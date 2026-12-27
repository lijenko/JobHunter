package com.jobhunter.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.infrastructure.scheduler.CollectionScheduler;
import com.jobhunter.auth.application.PasswordResetNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:authtest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=dono@auth.test",
        "job-hunter.security.password=senha-do-dono-123",
        "job-hunter.auth.invite-code=CONVITE-PILOTO",
        "job-hunter.auth.max-attempts=5",
        "spring.web.resources.static-locations=classpath:/static/"
})
class AuthIntegrationTest {
    @MockBean CollectionScheduler collectionScheduler;
    @MockBean PasswordResetNotifier resetNotifier;

    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private JsonNode body(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return content.isBlank() ? null : json.readTree(content);
    }

    private static RequestPostProcessor ip(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private void register(String email, String password, String invite, int expected) throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(csrf()).with(ip("10.0.0." + Math.abs(email.hashCode() % 200)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"inviteCode\":\"%s\",\"acceptTerms\":true}".formatted(email, password, invite)))
                .andExpect(status().is(expected));
    }

    private MockHttpSession login(String email, String password, int expected) throws Exception {
        MvcResult result = mvc.perform(post("/login").with(csrf()).with(ip("10.1.0." + Math.abs(email.hashCode() % 200)))
                        .accept(MediaType.APPLICATION_JSON)
                        .param("username", email).param("password", password))
                .andExpect(status().is(expected)).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void respostasTrazemCabecalhosDeSeguranca() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")))
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()"));
    }

    @Test
    void cadastroComConviteELoginPorSessao() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteRequired").value(true))
                .andExpect(jsonPath("$.google").value(false));

        register("carla@test.com", "senha-forte-123", "ERRADO", 400);
        register("carla@test.com", "curta", "CONVITE-PILOTO", 400);
        register("carla@test.com", "senha-forte-123", "CONVITE-PILOTO", 201);
        register("CARLA@test.com", "outra-senha-456", "CONVITE-PILOTO", 409);

        login("carla@test.com", "senha-errada-000", 401);
        MockHttpSession session = login("carla@test.com", "senha-forte-123", 200);
        mvc.perform(get("/api/v1/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carla@test.com"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.hasPassword").value(true));

        mvc.perform(post("/api/v1/applications").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"X\",\"jobTitle\":\"Y\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/applications").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"X\",\"jobTitle\":\"Y\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/admin/sources").session(session)).andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/me/password").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"senha-forte-123\",\"newPassword\":\"nova-senha-789\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/logout").session(session).with(csrf()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isUnauthorized());
        login("carla@test.com", "nova-senha-789", 200);
    }

    @Test
    void donoEntraComAdminPasswordEAcessaAdministracao() throws Exception {
        mvc.perform(get("/api/v1/admin/sources").with(httpBasic("dono@auth.test", "senha-do-dono-123")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/applications").with(httpBasic("dono@auth.test", "senha-do-dono-123"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"companyName\":\"X\",\"jobTitle\":\"Y\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/me").with(httpBasic("dono@auth.test", "senha-errada")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void redefinicaoDeSenhaPorTokenDeUsoUnico() throws Exception {
        register("dani@test.com", "senha-forte-123", "CONVITE-PILOTO", 201);

        mvc.perform(post("/api/v1/auth/password/forgot").with(csrf()).with(ip("10.2.0.1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ninguem@test.com\"}")).andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/auth/password/forgot").with(csrf()).with(ip("10.2.0.1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"dani@test.com\"}")).andExpect(status().isAccepted());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(resetNotifier).send(any(), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + 6);

        mvc.perform(post("/api/v1/auth/password/reset").with(csrf()).with(ip("10.2.0.1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"senha-nova-456\"}")).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/password/reset").with(csrf()).with(ip("10.2.0.1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"outra-senha-789\"}")).andExpect(status().isBadRequest());

        login("dani@test.com", "senha-forte-123", 401);
        login("dani@test.com", "senha-nova-456", 200);
    }

    @Test
    void limiteDeTentativasDeLogin() throws Exception {
        register("edu@test.com", "senha-forte-123", "CONVITE-PILOTO", 201);
        for (int i = 0; i < 5; i++) {
            login("edu@test.com", "errada-" + i + "-xxxx", 401);
        }
        login("edu@test.com", "senha-forte-123", 429);
    }

    @Test
    void limiteDeTentativasTambemValeParaHttpBasic() throws Exception {
        register("fabio@test.com", "senha-forte-123", "CONVITE-PILOTO", 201);
        mvc.perform(get("/api/v1/me").with(httpBasic("fabio@test.com", "senha-forte-123")).with(ip("10.3.0.1")))
                .andExpect(status().isOk());
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/api/v1/me").with(httpBasic("fabio@test.com", "errada-" + i)).with(ip("10.3.0.1")))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/v1/me").with(httpBasic("fabio@test.com", "senha-forte-123")).with(ip("10.3.0.2")))
                .andExpect(status().isTooManyRequests());
        mvc.perform(get("/api/v1/me").with(httpBasic("dono@auth.test", "senha-do-dono-123")).with(ip("10.3.0.1")))
                .andExpect(status().isTooManyRequests());
        mvc.perform(get("/api/v1/me").with(httpBasic("dono@auth.test", "senha-do-dono-123")).with(ip("10.3.0.2")))
                .andExpect(status().isOk());
    }

    @Test
    void apiSemSessaoRespondeJsonENavegadorVaiParaLogin() throws Exception {
        mvc.perform(get("/api/v1/jobs/recent")).andExpect(status().isUnauthorized());
        mvc.perform(get("/")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/app/")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }
}
