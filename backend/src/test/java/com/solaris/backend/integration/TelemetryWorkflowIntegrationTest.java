package com.solaris.backend.integration;

import com.jayway.jsonpath.JsonPath;
import com.solaris.backend.entity.EnergyReading;
import com.solaris.backend.entity.SolarSite;
import com.solaris.backend.entity.User;
import com.solaris.backend.entity.UserRole;
import com.solaris.backend.repository.DeviceRepository;
import com.solaris.backend.repository.EnergyReadingRepository;
import com.solaris.backend.repository.SolarSiteRepository;
import com.solaris.backend.repository.UserRepository;
import com.solaris.backend.security.JwtService;
import com.solaris.backend.service.AlertMonitoringService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TelemetryWorkflowIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SolarSiteRepository siteRepository;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private EnergyReadingRepository readingRepository;

    @Autowired
    private AlertMonitoringService monitoringService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Test
    void registeredDeviceFeedsOwnedSummaryAndAnExplainableAlert() throws Exception {
        User admin = userRepository.save(user("workflow-admin@example.com", UserRole.ADMIN));
        User homeowner = userRepository.save(user("workflow-owner@example.com", UserRole.HOMEOWNER));
        SolarSite site = siteRepository.save(SolarSite.builder()
                .owner(homeowner).code("HOME-SOLAR").name("Home array")
                .capacityKw(new BigDecimal("4.500")).active(true).build());
        User otherOwner = userRepository.save(user("workflow-other@example.com", UserRole.HOMEOWNER));

        String createdDevice = mockMvc.perform(post("/api/admin/devices")
                        .header("Authorization", bearer(jwtService.generateAccessToken(admin)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"inv-home","name":"Roof inverter","type":"SOLAR_INVERTER",
                                 "status":"ONLINE","siteId":%d}
                                """.formatted(site.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.identifier").value("INV-HOME"))
                .andReturn().getResponse().getContentAsString();

        Number deviceId = JsonPath.read(createdDevice, "$.id");
        var device = deviceRepository.findById(deviceId.longValue()).orElseThrow();
        Instant timestamp = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
        var reading = readingRepository.save(EnergyReading.builder()
                .device(device).site(site).timestamp(timestamp)
                .productionKwh(new BigDecimal("0.250")).consumptionKwh(new BigDecimal("2.000"))
                .gridImportKwh(new BigDecimal("1.750")).gridExportKwh(BigDecimal.ZERO).build());

        String ownerAccess = bearer(jwtService.generateAccessToken(homeowner));
        String otherAccess = bearer(jwtService.generateAccessToken(otherOwner));
        mockMvc.perform(get("/api/homeowner/energy/summary").header("Authorization", ownerAccess)
                        .param("siteId", site.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productionKwh").value(0.25))
                .andExpect(jsonPath("$.consumptionKwh").value(2))
                .andExpect(jsonPath("$.gridImportKwh").value(1.75))
                .andExpect(jsonPath("$.readingCount").value(1));
        mockMvc.perform(get("/api/homeowner/energy/readings").header("Authorization", otherAccess)
                        .param("siteId", site.getId().toString()))
                .andExpect(status().isNotFound());

        monitoringService.evaluate();
        monitoringService.evaluate();

        mockMvc.perform(get("/api/homeowner/alerts").header("Authorization", ownerAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("LOW_PRODUCTION"))
                .andExpect(jsonPath("$.content[0].message").value(allOf(
                        containsString("0.250 kWh"), containsString("1.000 kWh"),
                        containsString("reading #" + reading.getId()), containsString(timestamp.toString()),
                        containsString("INV-HOME"))));
        mockMvc.perform(get("/api/homeowner/alerts").header("Authorization", otherAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    private User user(String email, UserRole role) {
        return User.builder()
                .name(role.name())
                .email(email)
                .password(passwordEncoder.encode("password-123"))
                .role(role)
                .enabled(true)
                .build();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
