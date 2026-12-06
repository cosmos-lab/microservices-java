package com.example.userapi.user;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.userapi.AbstractApiTest;
import com.example.userapi.security.JwtProperties;
import com.example.userapi.security.JwtService;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class UserControllerTest extends AbstractApiTest {

  @Value("${app.jwt.secret}")
  private String secret;

  private ResultActions putUser(String token, long id, String jsonBody) throws Exception {
    return mvc.perform(
        put("/user/{id}", id)
            .header(AUTHORIZATION, bearer(token))
            .contentType(MediaType.APPLICATION_JSON)
            .content(jsonBody));
  }

  // ---------------------------------------------------------------- access token verification

  @Test
  void everyEndpointRejectsRequestsWithoutAToken() throws Exception {
    mvc.perform(get("/user")).andExpect(status().isUnauthorized());
    mvc.perform(get("/user/1")).andExpect(status().isUnauthorized());
    mvc.perform(post("/user").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(put("/user/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(delete("/user/1")).andExpect(status().isUnauthorized());
  }

  @Test
  void rejectsGarbageToken() throws Exception {
    mvc.perform(get("/user").header(AUTHORIZATION, "Bearer not-a-jwt"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"));
  }

  @Test
  void rejectsTokenWithoutBearerPrefix() throws Exception {
    mvc.perform(get("/user").header(AUTHORIZATION, adminToken())).andExpect(status().isUnauthorized());
  }

  @Test
  void rejectsTokenSignedWithAnotherKey() throws Exception {
    byte[] otherKey = new byte[32];
    Arrays.fill(otherKey, (byte) 7);
    JwtService forger = jwtService(Base64.getEncoder().encodeToString(otherKey), Duration.ofMinutes(15));
    String forged = forger.createAccessToken(1L, "admin", List.of("ADMIN"));

    mvc.perform(get("/user").header(AUTHORIZATION, bearer(forged))).andExpect(status().isUnauthorized());
  }

  @Test
  void rejectsExpiredToken() throws Exception {
    JwtService expiredIssuer = jwtService(secret, Duration.ofSeconds(-30));
    String expired = expiredIssuer.createAccessToken(1L, "admin", List.of("ADMIN"));

    mvc.perform(get("/user").header(AUTHORIZATION, bearer(expired))).andExpect(status().isUnauthorized());
  }

  private static JwtService jwtService(String base64Secret, Duration accessTtl) {
    return new JwtService(new JwtProperties(base64Secret, "user-api", accessTtl, Duration.ofDays(7)));
  }

  // ---------------------------------------------------------------- admin CRUD

  @Test
  void adminCanCreateReadUpdateListAndDeleteUsers() throws Exception {
    String admin = adminToken();
    String name = uniqueName("crud");

    // create
    MvcResult created =
        mvc.perform(
                post("/user")
                    .header(AUTHORIZATION, bearer(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body("username", name, "email", name + "@Example.com", "password", PASSWORD)))
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.username").value(name))
            .andExpect(jsonPath("$.email").value(name + "@example.com"))
            .andExpect(jsonPath("$.roles[0]").value("USER"))
            .andExpect(jsonPath("$.enabled").value(true))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andReturn();
    long id = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

    // get
    mvc.perform(get("/user/{id}", id).header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value(name));

    // update
    putUser(admin, id, body("email", "changed-" + name + "@example.com"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("changed-" + name + "@example.com"));

    // list with filter
    mvc.perform(get("/user").param("q", name).header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(id));

    // delete
    mvc.perform(delete("/user/{id}", id).header(AUTHORIZATION, bearer(admin))).andExpect(status().isNoContent());
    mvc.perform(get("/user/{id}", id).header(AUTHORIZATION, bearer(admin))).andExpect(status().isNotFound());
  }

  @Test
  void createWithDuplicateUsernameOrEmail_returns409() throws Exception {
    String admin = adminToken();
    String name = uniqueName("dup");
    createUser(admin, name);

    mvc.perform(
            post("/user")
                .header(AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("username", name, "email", "other-" + name + "@example.com", "password", PASSWORD)))
        .andExpect(status().isConflict());

    mvc.perform(
            post("/user")
                .header(AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("username", "other-" + name, "email", name + "@example.com", "password", PASSWORD)))
        .andExpect(status().isConflict());
  }

  @Test
  void createWithInvalidData_returns400WithFieldErrors() throws Exception {
    mvc.perform(
            post("/user")
                .header(AUTHORIZATION, bearer(adminToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("username", "a b", "email", "not-an-email", "password", "short")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").exists())
        .andExpect(jsonPath("$.errors.email").exists())
        .andExpect(jsonPath("$.errors.password").exists());
  }

  @Test
  void unknownUser_returns404() throws Exception {
    mvc.perform(get("/user/{id}", 999_999_999L).header(AUTHORIZATION, bearer(adminToken())))
        .andExpect(status().isNotFound());
  }

  @Test
  void list_paginatesAndRejectsUnsafeSortProperties() throws Exception {
    String admin = adminToken();
    String prefix = uniqueName("pg");
    createUser(admin, prefix + "-a");
    createUser(admin, prefix + "-b");
    createUser(admin, prefix + "-c");

    mvc.perform(
            get("/user")
                .param("q", prefix)
                .param("size", "2")
                .param("sort", "username,asc")
                .header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(3))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.content[0].username").value(prefix + "-a"));

    mvc.perform(get("/user").param("sort", "passwordHash,asc").header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isBadRequest());

    mvc.perform(get("/user").param("size", "1000").header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100));
  }

  @Test
  void admin_cannotDeleteDemoteOrDisableThemselves() throws Exception {
    String admin = adminToken();
    long adminId = userIdFromToken(admin);

    mvc.perform(delete("/user/{id}", adminId).header(AUTHORIZATION, bearer(admin)))
        .andExpect(status().isBadRequest());
    putUser(admin, adminId, body("roles", List.of("USER"))).andExpect(status().isBadRequest());
    putUser(admin, adminId, body("enabled", false)).andExpect(status().isBadRequest());
  }

  // ---------------------------------------------------------------- regular user permissions

  @Test
  void regularUser_canReadAndUpdateOnlyThemselves() throws Exception {
    String admin = adminToken();
    String nameA = uniqueName("usera");
    String nameB = uniqueName("userb");
    long idA = createUser(admin, nameA, "USER");
    long idB = createUser(admin, nameB, "USER");
    String tokenA = signIn(nameA, PASSWORD).get("accessToken").asText();

    // own record: allowed
    mvc.perform(get("/user/{id}", idA).header(AUTHORIZATION, bearer(tokenA)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value(nameA));
    putUser(tokenA, idA, body("email", "new-" + nameA + "@example.com")).andExpect(status().isOk());

    // someone else's record, list, create, delete: forbidden
    mvc.perform(get("/user/{id}", idB).header(AUTHORIZATION, bearer(tokenA))).andExpect(status().isForbidden());
    putUser(tokenA, idB, body("email", "x-" + nameB + "@example.com")).andExpect(status().isForbidden());
    mvc.perform(get("/user").header(AUTHORIZATION, bearer(tokenA))).andExpect(status().isForbidden());
    mvc.perform(
            post("/user")
                .header(AUTHORIZATION, bearer(tokenA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("username", uniqueName("x"), "email", "x@example.com", "password", PASSWORD)))
        .andExpect(status().isForbidden());
    mvc.perform(delete("/user/{id}", idB).header(AUTHORIZATION, bearer(tokenA))).andExpect(status().isForbidden());
    mvc.perform(delete("/user/{id}", idA).header(AUTHORIZATION, bearer(tokenA))).andExpect(status().isForbidden());

    // privilege escalation on their own record: forbidden
    putUser(tokenA, idA, body("roles", List.of("ADMIN"))).andExpect(status().isForbidden());
    putUser(tokenA, idA, body("enabled", true)).andExpect(status().isForbidden());
  }

  @Test
  void passwordChange_takesEffect_andRevokesRefreshTokens() throws Exception {
    String admin = adminToken();
    String name = uniqueName("pwd");
    long id = createUser(admin, name);
    String refreshToken = signIn(name, PASSWORD).get("refreshToken").asText();

    putUser(admin, id, body("password", "An0ther!Passw0rd")).andExpect(status().isOk());

    mvc.perform(
            post("/auth/sign")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("username", name, "password", PASSWORD)))
        .andExpect(status().isUnauthorized());
    signIn(name, "An0ther!Passw0rd");
    mvc.perform(
            post("/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("refreshToken", refreshToken)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void roleChange_appearsInTheNextAccessTokenIssuedFromARefreshToken() throws Exception {
    String admin = adminToken();
    String name = uniqueName("promote");
    long id = createUser(admin, name, "USER");
    var tokens = signIn(name, PASSWORD);

    // Still a plain USER: cannot list.
    mvc.perform(get("/user").header(AUTHORIZATION, bearer(tokens.get("accessToken").asText())))
        .andExpect(status().isForbidden());

    putUser(admin, id, body("roles", List.of("ADMIN", "USER"))).andExpect(status().isOk());

    // Role change is picked up when the access token is renewed with the refresh token.
    MvcResult renewed =
        mvc.perform(
                post("/auth/token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body("refreshToken", tokens.get("refreshToken").asText())))
            .andExpect(status().isOk())
            .andReturn();
    String newAccess = json.readTree(renewed.getResponse().getContentAsString()).get("accessToken").asText();

    mvc.perform(get("/user").header(AUTHORIZATION, bearer(newAccess))).andExpect(status().isOk());
  }
}
