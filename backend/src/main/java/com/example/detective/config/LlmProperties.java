package com.example.detective.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {
    private String apiKey = "";
    private String baseUrl = "https://api.openai.com/v1";
    private String model = "gpt-5.6-luna";
    private int maxOutputTokens = 1_200;
    private long turnLeaseSeconds = 120;
    private int compactionThreshold = 16;
    private int messagesToKeep = 8;
    private String promptVersion = "dialogue-v1";
    private String reasoningEffort = "low";
    private int maxContextCharacters = 120_000;
    private int recentMessageLimit = 12;
    private int evidenceResultLimit = 5;
    private int broadEvidenceResultLimit = 12;
    private int interviewResultLimit = 24;

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(int maxOutputTokens) { this.maxOutputTokens = maxOutputTokens; }
    public long getTurnLeaseSeconds() { return turnLeaseSeconds; }
    public void setTurnLeaseSeconds(long turnLeaseSeconds) { this.turnLeaseSeconds = turnLeaseSeconds; }
    public int getCompactionThreshold() { return compactionThreshold; }
    public void setCompactionThreshold(int compactionThreshold) { this.compactionThreshold = compactionThreshold; }
    public int getMessagesToKeep() { return messagesToKeep; }
    public void setMessagesToKeep(int messagesToKeep) { this.messagesToKeep = messagesToKeep; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
    public String getReasoningEffort() { return reasoningEffort; }
    public void setReasoningEffort(String reasoningEffort) { this.reasoningEffort = reasoningEffort; }
    public int getMaxContextCharacters() { return maxContextCharacters; }
    public void setMaxContextCharacters(int maxContextCharacters) { this.maxContextCharacters = maxContextCharacters; }
    public int getRecentMessageLimit() { return recentMessageLimit; }
    public void setRecentMessageLimit(int recentMessageLimit) { this.recentMessageLimit = recentMessageLimit; }
    public int getEvidenceResultLimit() { return evidenceResultLimit; }
    public void setEvidenceResultLimit(int evidenceResultLimit) { this.evidenceResultLimit = evidenceResultLimit; }
    public int getBroadEvidenceResultLimit() { return broadEvidenceResultLimit; }
    public void setBroadEvidenceResultLimit(int broadEvidenceResultLimit) { this.broadEvidenceResultLimit = broadEvidenceResultLimit; }
    public int getInterviewResultLimit() { return interviewResultLimit; }
    public void setInterviewResultLimit(int interviewResultLimit) { this.interviewResultLimit = interviewResultLimit; }
}
