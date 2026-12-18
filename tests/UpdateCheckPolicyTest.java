package me.ailinux.adventure;

public final class UpdateCheckPolicyTest {
    private static void expect(boolean wanted, boolean actual, String rule) {
        if(wanted != actual) throw new AssertionError(rule);
    }

    public static void main(String[] args) {
        long day = 86_400_000L;
        expect(false, UpdateCheckPolicy.due(false, 0, day), "disabled by default");
        expect(true, UpdateCheckPolicy.due(true, 0, day), "first enabled resume");
        expect(false, UpdateCheckPolicy.due(true, day, day), "repeat startup");
        expect(false, UpdateCheckPolicy.due(true, day, 2 * day - 1), "before cooldown");
        expect(true, UpdateCheckPolicy.due(true, day, 2 * day), "cooldown boundary");
        expect(true, UpdateCheckPolicy.due(true, 2 * day, day), "wall-clock correction");
        expect(false, UpdateCheckPolicy.due(true, 0, 0), "invalid time");
        System.out.println("UpdateCheckPolicyTest: 7 cases passed");
    }
}
