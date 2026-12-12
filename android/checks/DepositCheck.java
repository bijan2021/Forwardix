package ir.forwardix.app;

import java.util.Map;

public final class DepositCheck {
    public static void main(String[] args) {
        var card = Deposit.parse("واريز۵۴٬۳۲۰٬۰۰۰\nمانده654,321,003\n050904-15:21\nکارت2468*\nپیگیری 12345\nbki.ir", false);
        require(card != null && card.amount().equals("۵٬۴۳۲٬۰۰۰"), "card amount");
        require(card.balance().equals("۶۵٬۴۳۲٬۱۰۰٫۳"), "exact balance");
        require(card.format(null, Deposit.TEMPLATE, false, false).contains("کارت ۲۴۶۸*"), "unregistered card");
        String formatted = card.format("کشاورزی 4321 مویرگی", Deposit.TEMPLATE, true, true);
        require(formatted.contains("به کشاورزی ۴۳۲۱ مویرگی") && !formatted.contains("۲۴۶۸"), "card alias replaces identifier");
        require(formatted.contains("۱۴۰۵/۰۹/۰۴"), "year-first Persian date");
        require(Deposit.withMarker(formatted, "", "blue").split("\n")[0].endsWith("🔵"), "bank marker beside the date");
        require(Deposit.withMarker(formatted, "green", "blue").split("\n")[0].endsWith("🟢"), "account marker takes priority");
        require(Deposit.withMarker(formatted, "none", "blue").equals(formatted), "account opts out");
        require(Deposit.withMarker(formatted, "", "").equals(formatted), "legacy configuration");
        require(formatted.contains("۱۲۳۴۵") && formatted.contains("ارسال با تأخیر"), "reference and delay");
        var sms = "واریز پل123,450,000\nمانده700,010,003\n050904-14:43\n1000004321\nbki. ir";
        require(Deposit.parse(sms, false).amount().equals("۱۲٬۳۴۵٬۰۰۰"), "rial account");
        require(Deposit.parse(sms, true).amount().equals("۱۲۳٬۴۵۰٬۰۰۰"), "toman account");
        require(Deposit.parse(sms + "\nرمز 123", false) == null, "OTP excluded");
        require(Deposit.parse(sms.replace("123,450,000", "123,45,000"), false) == null, "invalid amount");
        require(Deposit.sender("+۹۸۹۱۲۳۴۵۶۷۸۹").equals(Deposit.sender("00989123456789")), "international alias");
        require(Deposit.sender("09123456789").equals(Deposit.sender("+989123456789")), "national alias");
        require(!Deposit.sender("+983000123").equals(Deposit.sender("3000123")), "exact bank number");
        String resalat = "10.1234567.1\n+98,765,400\n09/04_04:14\nمانده: 4,321,098,764";
        var resalatDeposit = Deposit.parse(resalat, false, 1405, 9);
        require(resalatDeposit != null && resalatDeposit.amount().equals("۹٬۸۷۶٬۵۴۰"), "Resalat amount");
        require(resalatDeposit.target("").equals("حساب ۱۰.۱۲۳۴۵۶۷.۱"), "Resalat account");
        require(resalatDeposit.format("حساب رسالت", Deposit.TEMPLATE, true, false).contains("۱۴۰۵/۰۹/۰۴"), "Resalat date");
        require(resalatDeposit.balance().equals("۴۳۲٬۱۰۹٬۸۷۶٫۴"), "Resalat balance");
        require(Deposit.parse(resalat.replace("+98", "-98"), false, 1405, 9) == null, "withdrawal excluded");
        require(Deposit.parse(resalat.replace("09/04", "12/29"), false, 1405, 1).day.endsWith("1404"), "new year rollover");
        String paya = "واریز پایا 321,000,000\nمانده7,654,321,234\n050904-19:22\n1000006789\nbki. ir";
        for (String type : new String[]{"پایا", "پل", "ساتنا", "بین بانکی", ""}) {
            var transfer = Deposit.parse(paya.replace("پایا", type), false);
            require(transfer != null && transfer.amount().equals("۳۲٬۱۰۰٬۰۰۰"), "transfer type: " + type);
        }
        for (String type : new String[]{"پایا ناموفق", "پایای لغوشده", "پایا برگشتی"}) {
            require(Deposit.parse(paya.replace("پایا", type), false) == null, "failed transfer: " + type);
        }
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
