package com.orderflow.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.orderflow.support.IntegrationTest;

/** The React build is served at /app/ to anonymous visitors, with client-side routes falling back to index.html. */
@IntegrationTest
class SpaHostingTest {

    @Autowired
    MockMvc mvc;

    @Test
    @WithMockUser(username = "visitor")
    void siteRootOpensTheReactAppForLoggedInUsers() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/app/"));
    }

    @Test
    void siteRootOpensTheReactAppForAnonymousVisitors() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/app/"));
        // The JSP login page is still served at its own path
        mvc.perform(get("/users/login")).andExpect(status().isOk());
    }

    @Test
    void appShellIsPublicAndNeverCached() throws Exception {
        mvc.perform(get("/app")).andExpect(redirectedUrl("/app/"));
        // MockMvc records the forward instead of following it, so check both hops
        mvc.perform(get("/app/")).andExpect(forwardedUrl("/app/index.html"));
        mvc.perform(get("/app/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<div id=\"root\">")))
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void clientSideRoutesFallBackToTheAppShell() throws Exception {
        mvc.perform(get("/app/orders/42"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<div id=\"root\">")));
        mvc.perform(get("/app/admin/products")).andExpect(status().isOk());
    }

    @Test
    void fingerprintedAssetsAreCachedAndMissingFilesAre404() throws Exception {
        mvc.perform(get("/app/assets/spa-test.js"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
        mvc.perform(get("/app/assets/missing.js")).andExpect(status().isNotFound());
    }
}
