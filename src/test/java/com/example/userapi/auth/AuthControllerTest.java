package com.example.userapi.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.userapi.AbstractApiTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class AuthControllerTest extends AbstractApiTest {

  private ResultActions signInRequest(String username, String password) throws Exception {
    return mvc.perform(
        post("/auth/sign")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body("username", username, "password", password)));
  }

  private ResultActions refresh(String refreshToken) throws Exception {
    return mvc.perform(
        post("/auth/token").contentType(MediaType.APPLICATION_JSON).content(body("refreshToken", refreshToken)));
  }

  @Test
  void signIn_withValidCredentials_returnsBearerTokens() throws Exception {
    signInRequest(ADMIN_USER, ADMIN_PASSWORD)
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", containsString("no-store")))
        .andExpect(jsonPath("$.tokenType").value("Bearer"))
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
        .andExpect(jsonPath("$.expiresIn").value(900));
  }

  @Test
  void signIn_ignoresCaseOfUsername() throws Exception {
    signInRequest("ADMIN", ADMIN_PASSWORD).andExpect(status().isOk());
  }

  @Test
  void signIn_withWrongPassword_returns401() throws Exception {
    signInRequest(ADMIN_USER, "wrong-password")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.detail").value("Invalid username or password"));
  }

  @Test
  void signIn_withUnknownUser_returns401WithSameMessage() throws Exception {
    signInRequest("nobody-" + System.nanoTime(), "whatever")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.detail").value("Invalid username or password"));
  }

  @Test
  void signIn_withBlankFields_returns400() throws Exception {
    signInRequest("", "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").exists())
        .andExpect(jsonPath("$.errors.password").exists());
  }

  @Test
  void token_rotatesRefreshToken_andRevokesEverythingWhenAnOldOneIsReplayed() throws Exception {
    String admin = adminToken();
    String username = uniqueName("rotate");
    long id = createUser(admin, username);

    String refresh1 = signIn(username, PASSWORD).get("refreshToken").asText();

    MvcResult ok =
        refresh(refresh1)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andReturn();
    JsonNode second = json.readTree(ok.getResponse().getContentAsString());
    String refresh2 = second.get("refreshToken").asText();
    assertThat(refresh2).isNotEqualTo(refresh1);

    // The access token issued by /auth/token is accepted by the API.
    mvc.perform(get("/user/{id}", id).header(AUTHORIZATION, bearer(second.get("accessToken").asText())))
        .andExpect(status().isOk());

    // Replaying the already-used refresh token is rejected and burns the whole token family.
    refresh(refresh1).andExpect(status().isUnauthorized());
    refresh(refresh2).andExpect(status().isUnauthorized());
  }

  @Test
  void token_withUnknownRefreshToken_returns401() throws Exception {
    refresh("this-is-not-a-real-refresh-token").andExpect(status().isUnauthorized());
  }

  @Test
  void token_withBlankBody_returns400() throws Exception {
    mvc.perform(post("/auth/token").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.refreshToken").exists());
  }

  @Test
  void accessToken_isNotAcceptedAsRefreshToken() throws Exception {
    refresh(adminToken()).andExpect(status().isUnauthorized());
  }

  @Test
  void refreshToken_isNotAcceptedAsAccessToken() throws Exception {
    String refreshToken = signIn(ADMIN_USER, ADMIN_PASSWORD).get("refreshToken").asText();
    mvc.perform(get("/user").header(AUTHORIZATION, bearer(refreshToken))).andExpect(status().isUnauthorized());
  }

  @Test
  void disabledUser_cannotSignInOrRefresh() throws Exception {
    String admin = adminToken();
    String username = uniqueName("disabled");
    long id = createUser(admin, username);
    String refreshToken = signIn(username, PASSWORD).get("refreshToken").asText();

    mvc.perform(
            put("/user/{id}", id)
                .header(AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("enabled", false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(false));

    signInRequest(username, PASSWORD).andExpect(status().isUnauthorized());
    refresh(refreshToken).andExpect(status().isUnauthorized());
  }
}
