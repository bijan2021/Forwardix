package ir.forwardix.app;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Deposit {
    static final String TEMPLATE = "تاریخ: {تاریخ}\nساعت: {ساعت}\n\nواریز {مبلغ} تومان\nبه {مقصد}\n"
            + "مانده: {مانده} تومان\nشماره پیگیری: {پیگیری}\n{تاخیر}";
    private static final String NUMBER = "([0-9]{1,3}(?:[,٬][0-9]{3})+|[0-9]+)";
    private static final String UNIT = "(?:\\s*(?:ریال|تومان))?$";
    private static final Pattern DEPOSIT = Pattern.compile("^واریز\\s*[:：]?\\s*"
            + "(?:([\\p{L}\\u200c]{1,30}(?:\\s+[\\p{L}\\u200c]{1,30}){0,4})\\s*)?[:：]?\\s*" + NUMBER + UNIT);
    private static final Pattern NON_CREDIT = Pattern.compile("ناموفق|نشد|لغو|ابطال|برگشت|رد[\\s\\u200c]*شد|عدم[\\s\\u200c]*واریز");
    private static final Pattern BALANCE = Pattern.compile("^مانده\\s*[:：]?\\s*" + NUMBER + UNIT);
    private static final Pattern REFERENCE = Pattern.compile("^(?:شماره|کد)?\\s*پیگیری\\s*[:：]?\\s*([0-9]+)$");
    private static final Pattern STAMP = Pattern.compile("([0-9]{2})([0-9]{2})([0-9]{2})-([0-9]{2}):([0-9]{2})");
    private static final Pattern ACCOUNT = Pattern.compile("(?:(کارت|حساب)\\s*[:：]?\\s*)?([0-9]{4,20})(\\**)");
    private static final Pattern RESALAT_ACCOUNT = Pattern.compile("[0-9]+(?:\\.[0-9]+){2,3}");
    private static final Pattern RESALAT_CREDIT = Pattern.compile("^\\+\\s*" + NUMBER + UNIT);
    private static final Pattern RESALAT_STAMP = Pattern.compile("([0-9]{2})/([0-9]{2})_([0-9]{2}):([0-9]{2})");
    private static final Pattern OTP = Pattern.compile("رمز|OTP|کد\\s*ت[اأ]یید", Pattern.CASE_INSENSITIVE);
    private static final Pattern MOBILE = Pattern.compile("(?:\\+98|0098)(9[0-9]{9})");

    final BigInteger rial;
    final BigInteger balanceRial;
    final String day;
    final String time;
    final String id;
    final String mask;
    final String reference;
    final boolean card;

    private Deposit(BigInteger rial, BigInteger balanceRial, String day, String time,
                    String id, String mask, String reference, boolean card) {
        this.rial = rial;
        this.balanceRial = balanceRial;
        this.day = day;
        this.time = time;
        this.id = id;
        this.mask = mask;
        this.reference = reference;
        this.card = card;
    }

    static String ascii(String value) {
        StringBuilder normalized = new StringBuilder();
        for (char c : value.toCharArray()) {
            int digit = Character.digit(c, 10);
            normalized.append(digit < 0 ? c : (char) ('0' + digit));
        }
        return normalized.toString();
    }

    static String fa(String value) {
        StringBuilder localized = new StringBuilder();
        for (char c : ascii(value).toCharArray()) {
            localized.append(c >= '0' && c <= '9' ? (char) ('۰' + c - '0') : c);
        }
        return localized.toString();
    }

    static String sender(String value) {
        String normalized = ascii(value).trim();
        Matcher mobile = MOBILE.matcher(normalized);
        return mobile.matches() ? "0" + mobile.group(1) : normalized;
    }

    private static BigInteger toRial(String value, boolean toman) {
        BigInteger amount = new BigInteger(value.replaceAll("[,٬]", ""));
        return toman ? amount.multiply(BigInteger.TEN) : amount;
    }

    static String money(BigInteger rial) {
        BigInteger[] amount = rial.divideAndRemainder(BigInteger.TEN);
        String whole = amount[0].toString().replaceAll("(\\d)(?=(\\d{3})+$)", "$1٬");
        return fa(whole + (amount[1].signum() == 0 ? "" : "٫" + amount[1]));
    }

    static Deposit parse(String raw, boolean toman) {
        return parse(raw, toman, 0, 0);
    }

    static Deposit parse(String raw, boolean toman, int receiptYear, int receiptMonth) {
        String text = ascii(raw).replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
                .replaceAll("[\\u061c\\u200e\\u200f]", "").trim();
        if (text.isEmpty() || OTP.matcher(text).find()) return null;
        String[] lines = text.split("\\s*\\r?\\n\\s*");
        Matcher deposit = DEPOSIT.matcher(lines[0]);
        BigInteger balance = null;
        String reference = "";
        for (String line : lines) {
            Matcher available = BALANCE.matcher(line);
            Matcher ref = REFERENCE.matcher(line);
            if (available.matches()) balance = toRial(available.group(1), toman);
            if (ref.matches()) reference = ref.group(1);
        }
        if (!deposit.matches()) {
            if (receiptYear == 0 || lines.length < 4 || balance == null
                    || !RESALAT_ACCOUNT.matcher(lines[0]).matches()) return null;
            Matcher credit = RESALAT_CREDIT.matcher(lines[1]);
            Matcher stamp = RESALAT_STAMP.matcher(lines[2]);
            if (!credit.matches() || !stamp.matches()) return null;
            int month = Integer.parseInt(stamp.group(1));
            int day = Integer.parseInt(stamp.group(2));
            BigInteger value = toRial(credit.group(1), toman);
            if (value.signum() <= 0 || !validStamp(month, day, stamp.group(3), stamp.group(4))) return null;
            int year = receiptMonth == 1 && month == 12 ? receiptYear - 1 : receiptYear;
            return new Deposit(value, balance, day + "-" + month + "-" + year,
                    stamp.group(3) + ":" + stamp.group(4), lines[0], "", reference, false);
        }
        String label = deposit.group(1);
        if (label != null && NON_CREDIT.matcher(label).find()) return null;
        BigInteger value = toRial(deposit.group(2), toman);
        if (value.signum() <= 0) return null;
        for (int i = 1; i + 1 < lines.length; i++) {
            Matcher date = STAMP.matcher(lines[i]);
            Matcher account = ACCOUNT.matcher(lines[i + 1]);
            if (!date.matches() || !account.matches()) continue;
            int month = Integer.parseInt(date.group(2));
            int day = Integer.parseInt(date.group(3));
            if (!validStamp(month, day, date.group(4), date.group(5))) return null;
            return new Deposit(value, balance, day + "-" + month + "-14" + date.group(1),
                    date.group(4) + ":" + date.group(5), account.group(2), account.group(3),
                    reference, "کارت".equals(account.group(1)));
        }
        return null;
    }

    private static boolean validStamp(int month, int day, String hour, String minute) {
        return month >= 1 && month <= 12 && day >= 1 && day <= (month > 6 ? 30 : 31)
                && Integer.parseInt(hour) <= 23 && Integer.parseInt(minute) <= 59;
    }

    static String displayDay(String day) {
        String[] fields = day.split("-");
        if (fields.length != 3) return fa(day);
        return fa(fields[2] + "/" + pad(fields[1]) + "/" + pad(fields[0]));
    }

    private static String pad(String value) { return value.length() == 1 ? "0" + value : value; }

    String amount() { return money(rial); }
    String balance() { return balanceRial == null ? "" : money(balanceRial); }

    String target(String alias) {
        if (alias == null || alias.isEmpty()) return fa((card ? "کارت " : "حساب ") + id + mask);
        return fa(alias);
    }

    static String marker(String color) {
        switch (color) {
            case "red": return "🔴";
            case "orange": return "🟠";
            case "yellow": return "🟡";
            case "green": return "🟢";
            case "blue": return "🔵";
            case "purple": return "🟣";
            case "brown": return "🟤";
            default: return "";
        }
    }

    static String withMarker(String message, String accountColor, String bankColor) {
        String marker = marker(accountColor.isEmpty() ? bankColor : accountColor);
        if (marker.isEmpty() || message.isEmpty()) return message;
        int end = message.indexOf('\n');
        if (end < 0) end = message.length();
        return "\u200F" + message.substring(0, end) + "\u2003" + marker + message.substring(end);
    }

    String format(String alias, String template, boolean showBalance, boolean delayed) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("تاریخ", "\u2066" + displayDay(day) + "\u2069");
        fields.put("ساعت", time);
        fields.put("مبلغ", amount());
        fields.put("مقصد", target(alias));
        fields.put("مانده", showBalance ? balance() : "");
        fields.put("پیگیری", reference);
        fields.put("تاخیر", delayed ? "ارسال با تأخیر" : "");
        StringBuilder result = new StringBuilder();
        for (String line : template.split("\n", -1)) {
            if ((fields.get("مانده").isEmpty() && line.contains("{مانده}"))
                    || (reference.isEmpty() && line.contains("{پیگیری}"))
                    || (!delayed && line.contains("{تاخیر}"))) continue;
            Matcher tokens = Pattern.compile("\\{([^}]+)\\}").matcher(line);
            StringBuffer expanded = new StringBuffer();
            while (tokens.find()) {
                String value = fields.getOrDefault(tokens.group(1), tokens.group());
                tokens.appendReplacement(expanded, Matcher.quoteReplacement(value));
            }
            tokens.appendTail(expanded);
            result.append(expanded).append('\n');
        }
        return fa(result.toString().trim());
    }
}
