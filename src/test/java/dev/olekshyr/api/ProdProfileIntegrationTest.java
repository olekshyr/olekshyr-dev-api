package dev.olekshyr.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The prod profile starts against real Postgres and Redis, and the actuator
 * serves only health, open without a key so the host can probe it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
@Import(TestcontainersConfiguration.class)
class ProdProfileIntegrationTest {

  @Autowired
  MockMvc mockMvc;

  @Test
  void healthAndProbes_needNoKey() throws Exception {
    mockMvc
      .perform(get("/actuator/health"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("UP"));
    mockMvc
      .perform(get("/actuator/health/liveness"))
      .andExpect(status().isOk());
    mockMvc
      .perform(get("/actuator/health/readiness"))
      .andExpect(status().isOk());
  }

  @Test
  void otherActuatorEndpoints_areNotExposed() throws Exception {
    mockMvc
      .perform(get("/actuator/env").header("X-Api-Key", "test-public-key"))
      .andExpect(status().isNotFound());
  }
}
