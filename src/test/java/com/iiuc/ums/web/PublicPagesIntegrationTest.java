package com.iiuc.ums.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Boots the whole application (with an in-memory H2 database instead of MySQL)
 * and renders every public page through Thymeleaf.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicPagesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void homepageRendersAllSections() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("home/index"))
                .andExpect(content().string(containsString("International Islamic University Chittagong")))
                .andExpect(content().string(containsString("id=\"about\"")))
                .andExpect(content().string(containsString("id=\"programs\"")))
                .andExpect(content().string(containsString("id=\"departments\"")))
                .andExpect(content().string(containsString("id=\"notices\"")))
                .andExpect(content().string(containsString("id=\"contact\"")))
                .andExpect(content().string(containsString("Computer Science and Engineering")))
                .andExpect(content().string(containsString("info@iiuc.ac.bd")));
    }

    @Test
    void navigationHasLoginRegisterAndContactLinks() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("href=\"/login\"")))
                .andExpect(content().string(containsString("href=\"/register\"")))
                .andExpect(content().string(containsString("href=\"/contact\"")));
    }

    @Test
    void contactPageRenders() throws Exception {
        mockMvc.perform(get("/contact"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Contact us")))
                .andExpect(content().string(containsString("mailto:acad@iiuc.ac.bd")));
    }

    @Test
    void loginAndRegisterPagesRender() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"remember-me\"")));
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/register/student\"")))
                .andExpect(content().string(containsString("href=\"/register/instructor\"")))
                .andExpect(content().string(containsString("href=\"/register/staff\"")));
    }

    @Test
    void statusPageShowsApplicationAndDatabaseUp() throws Exception {
        mockMvc.perform(get("/status"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"overall-status\">UP<")))
                .andExpect(content().string(containsString("id=\"database-status\"")));
    }

    @Test
    void statusApiReturnsJson() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.javaVersion").isNotEmpty())
                .andExpect(jsonPath("$.springBootVersion").isNotEmpty());
    }

    @Test
    void staticAssetsAndBootstrapAreServed() throws Exception {
        mockMvc.perform(get("/css/app.css")).andExpect(status().isOk());
        mockMvc.perform(get("/js/app.js")).andExpect(status().isOk());
        mockMvc.perform(get("/images/logo-placeholder.svg")).andExpect(status().isOk());
        mockMvc.perform(get("/webjars/bootstrap/5.3.3/css/bootstrap.min.css")).andExpect(status().isOk());
        mockMvc.perform(get("/webjars/bootstrap/5.3.3/js/bootstrap.bundle.min.js")).andExpect(status().isOk());
        mockMvc.perform(get("/webjars/bootstrap-icons/1.11.3/font/bootstrap-icons.css")).andExpect(status().isOk());
    }

    @Test
    void unknownPageReturns404ForSignedInUsers() throws Exception {
        mockMvc.perform(get("/this-page-does-not-exist").with(user("visitor").roles("STUDENT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownPageSendsAnonymousVisitorsToLogin() throws Exception {
        mockMvc.perform(get("/this-page-does-not-exist"))
                .andExpect(status().is3xxRedirection());
    }
}
