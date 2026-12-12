package ir.forwardix.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;

final class Settings {
    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("forwardix", Context.MODE_PRIVATE);
    }

    static Map<String, Boolean> senders(SharedPreferences prefs) {
        Map<String, Boolean> result = new LinkedHashMap<>();
        String fallback = prefs.getString("sender", "") + (prefs.getBoolean("toman", false) ? " | تومان" : "");
        for (String line : prefs.getString("senders", fallback).split("\n")) {
            String[] parts = line.trim().split("\\|", 2);
            String key = Deposit.sender(parts[0]);
            if (!key.isEmpty()) result.put(key, parts.length > 1 && parts[1].trim().equals("تومان"));
        }
        return result;
    }

    static String[] account(SharedPreferences prefs, Deposit deposit) {
        String key = (deposit.card ? "کارت " : "حساب ") + deposit.id;
        return aliases(prefs).getOrDefault(key, new String[]{"", "", "", ""});
    }

    static Map<String, String[]> aliases(SharedPreferences prefs) {
        Map<String, String[]> result = new LinkedHashMap<>();
        for (String line : prefs.getString("aliases", "").split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length >= 2) {
                result.put(Deposit.ascii(parts[0].trim()),
                        new String[]{parts[1].trim(), parts.length >= 3 ? Deposit.ascii(parts[2].trim()) : "",
                                parts.length >= 4 ? parts[3].trim() : "", parts.length >= 5 ? parts[4].trim() : ""});
            }
        }
        return result;
    }

    static String senderLines(Map<String, Boolean> senders) {
        StringBuilder lines = new StringBuilder();
        senders.forEach((sender, toman) -> lines.append(sender).append(toman ? " | تومان\n" : "\n"));
        return lines.toString();
    }

    static String aliasLines(Map<String, String[]> aliases) {
        StringBuilder lines = new StringBuilder();
        aliases.forEach((id, details) -> lines.append(id).append(" | ").append(details[0])
                .append(" | ").append(details[1]).append(" | ").append(details[2]).append(" | ").append(details[3]).append('\n'));
        return lines.toString();
    }

    static boolean validChat(String chat) {
        if (!chat.matches("-?[0-9]{1,19}")) return false;
        try { return Long.parseLong(chat) != 0L; }
        catch (NumberFormatException invalid) { return false; }
    }
    static boolean validToken(String token) { return token.matches("[0-9]+:[A-Za-z0-9_-]+"); }
}
