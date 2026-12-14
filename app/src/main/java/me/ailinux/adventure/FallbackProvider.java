package me.ailinux.adventure;

/** Honest fallback when no LLM provider is configured or it times out. */
public class FallbackProvider implements Provider {
    @Override public String fastReply(String role, String prompt) {
        return role + ": Ich bin da, Spetzl. (Offline-Fallback, kein LLM verbunden.)";
    }

    @Override public String gameMasterPlan(String stateSummary) {
        return "Spielmeister offline: nächster Raum wird aus der Zustandsmaschine erzeugt.";
    }

    @Override public String sceneImagePrompt(String roomDescription) {
        return "dark fantasy dungeon scene, " + roomDescription + ", painterly, no text";
    }
}
