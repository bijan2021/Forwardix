package ir.forwardix.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.icu.util.Calendar;
import android.icu.util.TimeZone;
import android.icu.util.ULocale;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Base64;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;

public final class DepositReceiver extends BroadcastReceiver {
    private static final Executor IO = Executors.newSingleThreadExecutor();

    @Override public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        IO.execute(() -> {
            try { process(app, intent); }
            finally { pending.finish(); }
        });
    }

    private static void process(Context context, Intent intent) {
        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0 || parts[0] == null || parts[0].getOriginatingAddress() == null) return;
        SharedPreferences settings = Settings.prefs(context);
        if (!settings.getBoolean("receiving", true)) return;
        String sender = Deposit.sender(parts[0].getOriginatingAddress());
        Boolean toman = Settings.senders(settings).get(sender);
        if (toman == null) return;
        StringBuilder body = new StringBuilder();
        for (SmsMessage part : parts) {
            if (part == null || part.getOriginatingAddress() == null || part.getMessageBody() == null
                    || !sender.equals(Deposit.sender(part.getOriginatingAddress()))) return;
            body.append(part.getMessageBody());
        }
        long received = System.currentTimeMillis();
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Tehran"), new ULocale("fa_IR@calendar=persian"));
        calendar.setTimeInMillis(received);
        Deposit deposit = Deposit.parse(body.toString(), toman, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1);
        if (deposit == null) return;
        String fingerprint = fingerprint(parts);
        if (fingerprint == null) return;
        String[] account = Settings.account(settings, deposit);
        String group = Settings.validChat(account[1]) ? account[1] : settings.getString("chat", "");
        String template = settings.getString("template", Deposit.TEMPLATE);
        boolean showBalance = settings.getBoolean("balance", false);
        String bankColor = settings.getString("bank-color:" + sender, "");
        try (DepositStore store = new DepositStore(context)) {
            store.add(fingerprint, received, deposit, deposit.target(account[0]),
                    Deposit.withMarker(deposit.format(account[0], template, showBalance, false), account[2], bankColor),
                    Deposit.withMarker(deposit.format(account[0], template, showBalance, true), account[2], bankColor), group);
        }
        DispatchJob.schedule(context);
    }

    private static String fingerprint(SmsMessage[] parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (SmsMessage part : parts) {
                byte[] data = part.getPdu();
                if (data == null) return null;
                digest.update((byte) (data.length >> 8));
                digest.update((byte) data.length);
                digest.update(data);
            }
            return Base64.encodeToString(digest.digest(), Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException unavailable) {
            return null;
        }
    }
}
