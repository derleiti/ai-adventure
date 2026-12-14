package me.ailinux.adventure;

/** Provider interface: NIM, local Ollama, other APIs interchangeable, no lock-in. */
public interface Provider {
    String fastReply(String role, String prompt);
    String gameMasterPlan(String stateSummary);
    String sceneImagePrompt(String roomDescription);
}
