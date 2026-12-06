package com.example.userapi;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Boots the whole app on in-memory H2 (profile "local", which also seeds the admin user). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
public abstract class AbstractApiTest {

  protected static final String ADMIN_USER = "admin";
  protected static final String ADMIN_PASSWORD = "Admin@12345";
  protected static final String PASSWORD = "Str0ng!Passw0rd";

  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper json;

  /** Builds a JSON object from alternating key, value arguments. */
  protected String body(Object... keyValues) throws Exception {
    Map<String, Object> map = new LinkedHashMap<>();
    for (int i = 0; i < keyValues.length; i += 2) {
      map.put((String) keyValues[i], keyValues[i + 1]);
    }
    return json.writeValueAsString(map);
  }

  protected JsonNode signIn(String username, String password) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/auth/sign")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body("username", username, "password", password)))
            .andExpect(status().isOk())
            .andReturn();
    return json.readTree(result.getResponse().getContentAsString());
  }

  protected String adminToken() throws Exception {
    return signIn(ADMIN_USER, ADMIN_PASSWORD).get("accessToken").asText();
  }

  /** Creates a user through the admin API and returns the new id. */
  protected long createUser(String adminToken, String username, String... roles) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/user")
                    .header(AUTHORIZATION, bearer(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        body(
                            "username", username,
                            "email", username + "@example.com",
                            "password", PASSWORD,
                            "roles", List.of(roles))))
            .andExpect(status().isCreated())
            .andReturn();
    return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
  }

  /** Reads the {@code uid} claim from an access token without verifying it (tests only). */
  protected long userIdFromToken(String accessToken) throws Exception {
    byte[] payload = Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]);
    return json.readTree(payload).get("uid").asLong();
  }

  protected static String bearer(String token) {
    return "Bearer " + token;
  }

  protected static String uniqueName(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }
}
