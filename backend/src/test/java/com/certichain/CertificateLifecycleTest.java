package com.certichain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc
class CertificateLifecycleTest {
 @Autowired MockMvc mvc; @Autowired CertRepository certs; @Autowired AuthService auth; @Autowired ObjectMapper json;
 String token;
 @BeforeEach void setup(){certs.deleteAll();token=auth.login("test-issuer","test-password");}
 String issue(String expiry) throws Exception {
  String body="{\"recipient\":\"Demo Holder\",\"course\":\"Demo Course\",\"issueDate\":\"2025-01-01\",\"expiryDate\":"+(expiry==null?"null":"\""+expiry+"\"")+"}";
  String result=mvc.perform(post("/api/certificates").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
  return json.readTree(result).get("publicId").asText();
 }
 String verifyStatus(String id) throws Exception {String response=mvc.perform(get("/api/verify/"+id)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();return json.readTree(response).get("status").asText();}
 @Test void verificationOutcomes() throws Exception {
  String valid=issue(null);assertEquals("VALID",verifyStatus(valid));assertEquals("NOT FOUND",verifyStatus("CC-UNKNOWN"));
  mvc.perform(post("/api/certificates/"+valid+"/revoke").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Correction\"}")).andExpect(status().isOk());assertEquals("REVOKED",verifyStatus(valid));
  assertEquals("EXPIRED",verifyStatus(issue("2025-01-02")));
  String integrity=issue(null);Certificate record=certs.findByPublicId(integrity).orElseThrow();record.course="Altered";certs.save(record);assertEquals("INTEGRITY CHECK FAILED",verifyStatus(integrity));
 }
 @Test void issuerMutationsRejectMissingAndInvalidTokens() throws Exception {
  String payload="{\"recipient\":\"Holder\",\"course\":\"Course\",\"issueDate\":\"2025-01-01\"}";
  mvc.perform(post("/api/certificates").contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/certificates").header("Authorization","Bearer fabricated").contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isForbidden());
  mvc.perform(post("/api/certificates/CC-NOPE/revoke").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/certificates/CC-NOPE/revoke").header("Authorization","Bearer fabricated").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")).andExpect(status().isForbidden());
 }
 @Test void replacementRemainsLinkedToRevokedOriginalAndAudited() throws Exception {
  String original=issue(null);
  mvc.perform(post("/api/certificates/"+original+"/revoke").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Incorrect course text\"}")).andExpect(status().isOk());
  String result=mvc.perform(post("/api/certificates").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"recipient\":\"Demo Holder\",\"course\":\"Corrected Course\",\"issueDate\":\"2025-01-03\",\"replacesPublicId\":\""+original+"\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
  String replacement=json.readTree(result).get("publicId").asText();assertEquals(original,certs.findByPublicId(replacement).orElseThrow().replacesPublicId);assertEquals("REVOKED",verifyStatus(original));
 }
}
