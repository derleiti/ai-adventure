package me.ailinux.adventure;

/** Honest fallback when no LLM provider is configured or it times out. */
public class FallbackProvider implements Provider {
    @Override public String fastReply(String role, String prompt) {
        return role + ": Ich bin da, Spetzl. (Offline-Fallback, no LLM verbanden.)";
    }

    @Override public String gameMasterPlan(String stateSummary) {
        return "Gamemaster offline: next Room becomes aus the state machine.";
    }

    @Override public String sceneImagePrompt(String roomDescription) {
        return "dark fantasy dungeon scene, " + roomDescription + ", painterly, no text";
    }
}
