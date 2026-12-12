package ir.forwardix.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.icu.text.SimpleDateFormat;
import android.icu.util.TimeZone;
import android.icu.util.ULocale;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int EXPORT = 20;
    private static final int SURFACE = Color.rgb(243, 246, 239);
    private static final int PANEL = Color.WHITE;
    private static final int INK = Color.rgb(24, 33, 49);
    private static final int MUTED = Color.rgb(74, 88, 104);
    private static final int LIME = Color.rgb(217, 245, 130);
    private static final int ACTIVE = Color.rgb(50, 83, 32);
    private static final String[] COLORS = {"", "none", "red", "orange", "yellow", "green", "blue", "purple", "brown"};
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private Typeface font = Typeface.DEFAULT;
    private String screen = "home";
    private LinearLayout content;
    private ImageButton sendToggle;
    private ImageButton smsToggle;
    private CheckBox sendingSetting;
    private final Runnable refreshHome = () -> runOnUiThread(() -> {
        if (screen.equals("home") && content != null) {
            content.removeAllViews();
            home();
        }
    });

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Settings.prefs(this);
        installFont(prefs.getString("font", ""));
        show("home");
    }

    @Override public void onResume() {
        super.onResume();
        if (prefs != null) {
            DispatchJob.schedule(this);
            if (!screen.equals("settings")) show(screen);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        DepositStore.observe(refreshHome);
    }

    @Override protected void onStop() {
        DepositStore.unobserve(refreshHome);
        super.onStop();
    }

    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    private void show(String page) {
        screen = page;
        sendingSetting = null;
        LinearLayout shell = column();
        shell.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        shell.setBackgroundColor(SURFACE);
        shell.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(4), dp(12), dp(4));
        TextView heading = text("فورواردیکس", 24, INK, true);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        sendToggle = icon(R.drawable.send_status, () -> {
            boolean enable = prefs.getBoolean("paused", true);
            prefs.edit().putBoolean("paused", !enable).apply();
            if (enable) DispatchJob.schedule(this);
            if (sendingSetting != null) sendingSetting.setChecked(enable);
            updateToggles();
            toast(enable ? "ارسال خودکار روشن شد." : "ارسال خودکار خاموش شد.");
        });
        smsToggle = icon(R.drawable.sms_status, this::toggleSms);
        header.addView(sendToggle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        header.addView(smsToggle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        shell.addView(header);
        updateToggles();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = column();
        content.setPadding(dp(16), dp(4), dp(16), dp(16));
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout nav = new LinearLayout(this);
        nav.setPadding(dp(8), dp(4), dp(8), dp(4));
        nav.setBackgroundColor(PANEL);
        tab(nav, "خانه", "home");
        tab(nav, "تاریخچه", "history");
        tab(nav, "تنظیمات", "settings");
        shell.addView(nav);
        setContentView(shell);
        if (page.equals("settings")) settings();
        else if (page.equals("history")) history();
        else home();
    }

    private ImageButton icon(int image, Runnable action) {
        ImageButton button = new ImageButton(this);
        android.util.TypedValue background = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, background, true)) {
            button.setBackgroundResource(background.resourceId);
        }
        button.setImageResource(image);
        button.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private void updateToggles() {
        boolean sendEnabled = !prefs.getBoolean("paused", true);
        boolean connected = Settings.validToken(prefs.getString("token", "")) && Settings.validChat(prefs.getString("chat", ""));
        boolean smsEnabled = prefs.getBoolean("receiving", true)
                && checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        iconState(sendToggle, sendEnabled ? R.drawable.send_status : R.drawable.send_status_off, sendEnabled,
                sendEnabled && !connected ? Color.rgb(138, 79, 18) : sendEnabled ? ACTIVE : MUTED,
                !sendEnabled ? "ارسال خودکار خاموش است" : connected ? "ارسال خودکار روشن است" : "ارسال روشن است. اتصال بله تنظیم نشده است.");
        iconState(smsToggle, smsEnabled ? R.drawable.sms_status : R.drawable.sms_status_off, smsEnabled, smsEnabled ? ACTIVE : MUTED,
                smsEnabled ? "دریافت پیامک روشن است" : "دریافت پیامک خاموش است");
    }

    private void iconState(ImageButton icon, int image, boolean enabled, int tint, String label) {
        icon.setImageResource(image);
        icon.setSelected(enabled);
        icon.setColorFilter(tint);
        icon.setAlpha(enabled ? 1f : .68f);
        icon.setContentDescription(label + "، برای تغییر لمس کنید.");
    }

    private void toggleSms() {
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS}, 1);
            return;
        }
        boolean enable = !prefs.getBoolean("receiving", true);
        prefs.edit().putBoolean("receiving", enable).apply();
        updateToggles();
        toast(enable ? "دریافت پیامک روشن شد." : "دریافت پیامک خاموش شد.");
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != 1) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("receiving", true).apply();
        }
        updateToggles();
    }

    private void tab(LinearLayout nav, String label, String page) {
        Button tab = button(label, () -> show(page));
        tab.setTextColor(screen.equals(page) ? ACTIVE : INK);
        tab.setBackgroundColor(PANEL);
        tab.setSelected(screen.equals(page));
        nav.addView(tab, new LinearLayout.LayoutParams(0, dp(48), 1));
    }

    private void home() {
        try (DepositStore store = new DepositStore(this); Cursor cursor = store.history(true)) {
            if (cursor.moveToFirst()) {
                depositCard(cursor, true);
                if (cursor.moveToNext()) {
                    title("واریزهای قبلی");
                    do {
                        depositCard(cursor, false);
                    } while (cursor.moveToNext());
                }
            } else {
                block("هنوز واریزی ثبت نشده", "پس از ثبت سرشماره و دادن مجوز پیامک، واریزها اینجا نمایش داده می‌شوند.");
            }
        }
    }

    private void depositCard(Cursor row, boolean latest) {
        LinearLayout card = panel(latest ? LIME : PANEL);
        if (latest) card.addView(text("آخرین واریز", 13, INK, false));
        card.addView(text(Deposit.money(new BigInteger(row.getString(3))) + " تومان", latest ? 27 : 22, INK, true));
        card.addView(text(row.getString(2), 15, INK, false));
        card.addView(text("\u2066" + Deposit.displayDay(row.getString(0)) + "\u2069 · " + row.getString(1), 13, INK, false));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        if (!latest) params.bottomMargin = dp(8);
        content.addView(card, params);
    }

    private void history() {
        title("خلاصهٔ واریزهای امروز");
        SimpleDateFormat calendar = new SimpleDateFormat("d-M-yyyy", new ULocale("fa_IR@calendar=persian"));
        calendar.setTimeZone(TimeZone.getTimeZone("Asia/Tehran"));
        String today = Deposit.ascii(calendar.format(new Date()));
        try (DepositStore store = new DepositStore(this); Cursor totals = store.day(today)) {
            Map<String, BigInteger> sum = new LinkedHashMap<>();
            Map<String, Integer> count = new LinkedHashMap<>();
            while (totals.moveToNext()) {
                String target = totals.getString(0);
                sum.merge(target, new BigInteger(totals.getString(1)), BigInteger::add);
                count.merge(target, 1, Integer::sum);
            }
            if (sum.isEmpty()) block("\u2066" + Deposit.displayDay(today) + "\u2069", "امروز واریزی ثبت نشده است.");
            for (Map.Entry<String, BigInteger> total : sum.entrySet()) {
                block(total.getKey(), count.get(total.getKey()) + " واریز · " + Deposit.money(total.getValue()) + " تومان");
            }
            title("تاریخچهٔ واریزها");
            content.addView(button("دریافت خروجی اکسل", this::chooseExport));
            try (Cursor items = store.history(true)) {
                while (items.moveToNext()) {
                    block(Deposit.money(new BigInteger(items.getString(3))) + " تومان",
                            items.getString(2) + "\n\u2066" + Deposit.displayDay(items.getString(0)) + "\u2069 · " + items.getString(1)
                                    + " · " + status(items.getString(4)));
                }
            }
        }
    }

    private void settings() {
        title("ارسال به بله");
        content.addView(button("اتصال به بات بله", this::connection));
        CheckBox enabled = check("ارسال خودکار", !prefs.getBoolean("paused", true));
        sendingSetting = enabled;
        enabled.setOnCheckedChangeListener((button, value) -> {
            prefs.edit().putBoolean("paused", !value).apply();
            if (value) DispatchJob.schedule(this);
            updateToggles();
        });
        content.addView(enabled);
        CheckBox balance = check("نمایش مانده", prefs.getBoolean("balance", false));
        balance.setOnCheckedChangeListener((button, value) -> prefs.edit().putBoolean("balance", value).apply());
        content.addView(balance);
        content.addView(button("اعطای مجوز دریافت پیامک", () -> {
            if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) {
                toast("مجوز دریافت پیامک فعال است.");
            } else {
                requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS}, 1);
            }
        }));
        title("بانک‌ها و سرشماره‌ها");
        for (Map.Entry<String, Boolean> entry : Settings.senders(prefs).entrySet()) {
            String number = entry.getKey();
            String bank = prefs.getString("bank:" + number, "");
            String marker = Deposit.marker(prefs.getString("bank-color:" + number, ""));
            content.addView(button(Deposit.fa((marker.isEmpty() ? "" : marker + " ")
                    + (bank.isEmpty() ? "" : bank + " · ") + number), () -> senderEditor(number)));
        }
        content.addView(button("افزودن سرشماره", () -> senderEditor("")));
        title("نام حساب‌ها و کارت‌ها");
        Map<String, String[]> aliases = Settings.aliases(prefs);
        for (Map.Entry<String, String[]> entry : aliases.entrySet()) {
            String key = entry.getKey();
            String[] record = entry.getValue();
            if (key.startsWith("کارت ") && !record[3].isEmpty() && aliases.containsKey(record[3])) continue;
            String marker = Deposit.marker(record[2]);
            String title = (record[0].isEmpty() ? "" : record[0] + " · ") + key
                    + (record[3].isEmpty() ? "" : " · " + record[3]);
            content.addView(button(Deposit.fa((marker.isEmpty() ? "" : marker + " ") + title), () -> accountEditor(key)));
        }
        content.addView(button("افزودن حساب یا کارت", () -> accountEditor("")));
        title("قالب پیام");
        EditText template = field(prefs.getString("template", Deposit.TEMPLATE), "قالب پیام", 6, true);
        content.addView(template);
        content.addView(button("بازگرداندن قالب پیش‌فرض", () -> template.setText(Deposit.TEMPLATE)));
        content.addView(button("ذخیرهٔ قالب پیام", () -> {
            String value = template.getText().toString().trim();
            if (!value.contains("{مبلغ}") || !value.contains("{مقصد}") || value.length() > 2500) {
                template.setError("قالب باید مبلغ و مقصد را داشته باشد و حداکثر ۲٬۵۰۰ نویسه باشد.");
                return;
            }
            prefs.edit().putString("template", value).apply();
            toast("تنظیمات ذخیره شد.");
        }));
    }

    private void senderEditor(String existing) {
        Map<String, Boolean> senders = Settings.senders(prefs);
        LinearLayout form = editorForm();
        EditText bank = labeled(form, "نام بانک", prefs.getString("bank:" + existing, ""), "مثلاً رسالت");
        EditText sender = labeled(form, "سرشمارهٔ پیامک", existing, "");
        sender.setTextDirection(View.TEXT_DIRECTION_LTR);
        CheckBox toman = check("مبلغ پیامک به تومان است", Boolean.TRUE.equals(senders.get(existing)));
        form.addView(toman);
        Spinner color = colorPicker(form, "نشان رنگی بانک در بله", prefs.getString("bank-color:" + existing, ""), false);
        editor(existing, "سرشمارهٔ بانک", form, () -> {
            String number = Deposit.sender(sender.getText().toString());
            if (number.isEmpty() || number.contains("|") || (senders.containsKey(number) && !number.equals(existing))) {
                sender.setError("سرشمارهٔ معتبر و ثبت‌نشده وارد کنید.");
                return false;
            }
            senders.remove(existing);
            senders.put(number, toman.isChecked());
            prefs.edit().remove("bank:" + existing).putString("bank:" + number, bank.getText().toString().trim())
                    .remove("bank-color:" + existing).putString("bank-color:" + number, COLORS[color.getSelectedItemPosition()])
                    .putString("senders", Settings.senderLines(senders)).apply();
            return true;
        }, () -> {
            senders.remove(existing);
            prefs.edit().remove("bank:" + existing).remove("bank-color:" + existing)
                    .putString("senders", Settings.senderLines(senders)).apply();
        });
    }

    private void accountEditor(String existing) {
        Map<String, String[]> aliases = Settings.aliases(prefs);
        String[] saved = aliases.getOrDefault(existing, new String[]{"", "", "", ""});
        String linked = saved[3];
        String accountKey = existing.startsWith("حساب ") ? existing : linked;
        String cardKey = existing.startsWith("کارت ") ? existing : linked;
        LinearLayout form = editorForm();
        EditText label = labeled(form, "نام حساب", saved[0], "مثلاً حساب نمونهٔ الف");
        EditText account = labeled(form, "شمارهٔ حساب", accountKey.startsWith("حساب ") ? accountKey.substring(5) : "", "اختیاری");
        EditText card = labeled(form, "شمارهٔ کارت", cardKey.startsWith("کارت ") ? cardKey.substring(5) : "", "۴ رقم آخر کارت");
        EditText group = labeled(form, "شناسهٔ گفت‌وگوی اختصاصی بله", saved[1], "اختیاری");
        Spinner color = colorPicker(form, "نشان مشترک حساب و کارت در بله", saved[2], true);
        for (EditText numeric : new EditText[]{account, card, group}) numeric.setTextDirection(View.TEXT_DIRECTION_LTR);
        editor(existing, "نام حساب یا کارت", form, () -> {
            String accountId = Deposit.ascii(account.getText().toString().trim());
            String cardId = Deposit.ascii(card.getText().toString().trim());
            String chat = Deposit.ascii(group.getText().toString().trim()).replace('−', '-');
            String name = label.getText().toString().trim();
            if (accountId.isEmpty() && cardId.isEmpty()) {
                account.setError("شمارهٔ حساب یا چهار رقم آخر کارت را وارد کنید.");
                return false;
            }
            if (!accountId.isEmpty() && !accountId.matches("[0-9]{4,20}|[0-9]+(?:\\.[0-9]+){2,3}")) {
                account.setError("شمارهٔ حساب معتبر وارد کنید.");
                return false;
            }
            if (!cardId.isEmpty() && !cardId.matches("[0-9]{4}")) {
                card.setError("چهار رقم آخر کارت را وارد کنید.");
                return false;
            }
            if (!chat.isEmpty() && !Settings.validChat(chat)) {
                group.setError("شناسهٔ عددی گفت‌وگو را وارد کنید.");
                return false;
            }
            if (name.contains("|")) {
                label.setError("نام را بدون نویسهٔ | وارد کنید.");
                return false;
            }
            String newAccount = accountId.isEmpty() ? "" : "حساب " + accountId;
            String newCard = cardId.isEmpty() ? "" : "کارت " + cardId;
            if (alreadyRegistered(aliases, newAccount, existing, linked)) {
                account.setError("این حساب قبلاً ثبت شده است.");
                return false;
            }
            if (alreadyRegistered(aliases, newCard, existing, linked)) {
                card.setError("این کارت قبلاً ثبت شده است.");
                return false;
            }
            String[] oldAccount = aliases.get(newAccount);
            String[] oldCard = aliases.get(newCard);
            aliases.remove(existing);
            aliases.remove(linked);
            String selected = COLORS[color.getSelectedItemPosition()];
            if (!newAccount.isEmpty()) aliases.put(newAccount,
                    linkedDetails(newAccount, existing, oldAccount, saved, name, chat, selected, newCard));
            if (!newCard.isEmpty()) aliases.put(newCard,
                    linkedDetails(newCard, existing, oldCard, saved, name, chat, selected, newAccount));
            prefs.edit().putString("aliases", Settings.aliasLines(aliases)).apply();
            return true;
        }, () -> {
            aliases.remove(existing);
            aliases.remove(linked);
            prefs.edit().putString("aliases", Settings.aliasLines(aliases)).apply();
        });
    }

    private boolean alreadyRegistered(Map<String, String[]> aliases, String key, String existing, String linked) {
        String[] record = aliases.get(key);
        return record != null && !key.equals(existing) && !key.equals(linked)
                && (existing.isEmpty() || !record[3].isEmpty());
    }

    private String[] linkedDetails(String key, String existing, String[] old, String[] saved,
                                   String name, String chat, String color, String partner) {
        if (old != null && !key.equals(existing)) {
            if (!old[0].equals(saved[0])) name = old[0];
            if (!old[1].equals(saved[1])) chat = old[1];
        }
        return new String[]{name, chat, color, partner};
    }

    private Spinner colorPicker(LinearLayout form, String label, String current, boolean account) {
        String[] labels = {account ? "رنگ بانک" : "پیش‌فرض (بدون نشان)", "بدون نشان", "🔴 قرمز", "🟠 نارنجی",
                "🟡 زرد", "🟢 سبز", "🔵 آبی", "🟣 بنفش", "🟤 قهوه‌ای"};
        Spinner input = new Spinner(this);
        input.setId(View.generateViewId());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        input.setAdapter(adapter);
        for (int i = 0; i < COLORS.length; i++) if (COLORS[i].equals(current)) input.setSelection(i);
        input.setMinimumHeight(dp(48));
        TextView title = text(label, 14, INK, true);
        title.setLabelFor(input.getId());
        form.addView(title);
        form.addView(input);
        return input;
    }

    private LinearLayout editorForm() {
        LinearLayout form = panel(PANEL);
        form.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return form;
    }

    private EditText labeled(LinearLayout form, String title, String value, String hint) {
        EditText input = field(value, hint, 1, true);
        input.setId(View.generateViewId());
        TextView label = text(title, 14, INK, true);
        label.setLabelFor(input.getId());
        form.addView(label);
        form.addView(input);
        return input;
    }

    private void editor(String existing, String title, LinearLayout form, java.util.function.BooleanSupplier save, Runnable remove) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(title).setView(scroll)
                .setNegativeButton("بستن", null).setPositiveButton("ذخیره", null);
        if (!existing.isEmpty()) builder.setNeutralButton("حذف", (dialog, which) -> { remove.run(); show("settings"); });
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            if (!save.getAsBoolean()) return;
            dialog.dismiss();
            show("settings");
        }));
        dialog.show();
    }

    private void connection() {
        LinearLayout form = panel(PANEL);
        form.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        form.addView(text("برای گروه، بات را به گروه اضافه کنید. برای گفت‌وگوی خصوصی، ابتدا در بله با بات گفت‌وگو را شروع کنید.", 13, INK, false));
        EditText token = field("", prefs.getString("token", "").isEmpty() ? "توکن بات" : "توکن جدید (اختیاری)", 1, false);
        token.setTransformationMethod(PasswordTransformationMethod.getInstance());
        token.setTextDirection(View.TEXT_DIRECTION_LTR);
        form.addView(token);
        EditText chat = field(prefs.getString("chat", ""), "شناسهٔ گفت‌وگوی بله", 1, true);
        chat.setTextDirection(View.TEXT_DIRECTION_LTR);
        form.addView(chat);
        TextView feedback = text("", 13, MUTED, false);
        form.addView(button("ارسال پیام آزمایشی", () -> {
            String secret = token(token);
            String id = group(chat);
            if (secret == null || id == null) return;
            feedback.setText("در حال ارسال پیام آزمایشی…");
            IO.execute(() -> {
                Bale.Result result = Bale.send(secret, id, "پیام آزمایشی فورواردیکس");
                runOnUiThread(() -> feedback.setText(result == Bale.Result.SENT ? "پیام آزمایشی ارسال شد." :
                        result == Bale.Result.UNKNOWN ? "نتیجه مشخص نیست. گفت‌وگو را بررسی کنید." :
                        "ارسال انجام نشد. اینترنت، توکن و شناسه را بررسی کنید."));
            });
        }));
        form.addView(feedback);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("اتصال به بات بله").setView(form)
                .setNegativeButton("بستن", null).setPositiveButton("ذخیره", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String secret = token(token);
            String id = group(chat);
            if (secret == null || id == null) return;
            prefs.edit().putString("token", secret).putString("chat", id).apply();
            DispatchJob.schedule(this);
            updateToggles();
            dialog.dismiss();
            toast("اتصال ذخیره شد.");
        }));
        dialog.show();
    }

    private String token(EditText input) {
        String value = Deposit.ascii(input.getText().toString().trim());
        if (value.isEmpty()) value = prefs.getString("token", "");
        if (Settings.validToken(value)) return value;
        input.setError("توکن معتبر بات را وارد کنید.");
        return null;
    }

    private String group(EditText input) {
        String value = Deposit.ascii(input.getText().toString().trim()).replace('−', '-');
        if (Settings.validChat(value)) return value;
        input.setError("شناسهٔ عددی گفت‌وگو را وارد کنید.");
        return null;
    }

    private void chooseExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "Forwardix.csv");
        startActivityForResult(intent, EXPORT);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == EXPORT) {
            IO.execute(() -> {
                boolean saved = export(uri);
                runOnUiThread(() -> toast(saved ? "فایل گزارش ذخیره شد." : "ذخیرهٔ فایل گزارش انجام نشد."));
            });
        }
    }

    private boolean installFont(String value) {
        if (value.isEmpty()) return false;
        try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(Uri.parse(value), "r")) {
            if (file == null) return false;
            Typeface candidate = new Typeface.Builder(file.getFileDescriptor()).build();
            if (candidate == null) return false;
            font = candidate;
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    private boolean export(Uri uri) {
        try (DepositStore store = new DepositStore(this); Cursor rows = store.history(false);
             OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) return false;
            out.write("\uFEFFتاریخ,ساعت,مقصد,مبلغ تومان,وضعیت,شماره پیگیری\r\n".getBytes(StandardCharsets.UTF_8));
            while (rows.moveToNext()) {
                String line = csv(Deposit.displayDay(rows.getString(0))) + "," + csv(rows.getString(1)) + "," + csv(rows.getString(2)) + ","
                    + csv(Deposit.money(new BigInteger(rows.getString(3)))) + "," + csv(status(rows.getString(4))) + ","
                    + csv(rows.getString(5)) + "\r\n";
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (IOException | SecurityException error) {
            return false;
        }
    }

    private static String csv(String value) {
        String safe = Deposit.fa(value == null ? "" : value);
        if (safe.matches("^[\\s]*[=+\\-@][\\s\\S]*")) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static String status(String value) {
        switch (value) {
            case "sent": return "ارسال شده";
            case "sending": return "در حال ارسال";
            case "rejected": return "بله پیام را نپذیرفت";
            case "unknown": return "نتیجهٔ ارسال نامشخص";
            default: return "در صف ارسال";
        }
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout panel(int fill) {
        LinearLayout view = column();
        view.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(14));
        view.setBackground(shape);
        return view;
    }

    private void block(String label, String detail) {
        LinearLayout view = panel(PANEL);
        view.addView(text(label, 15, INK, true));
        view.addView(text(detail, 13, MUTED, false));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        content.addView(view, params);
    }

    private void title(String label) {
        TextView view = text(label, 16, INK, true);
        view.setPadding(0, dp(14), 0, dp(6));
        content.addView(view);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(Deposit.fa(value));
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(font, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private Button button(String label, Runnable action) {
        Button view = new Button(this);
        view.setText(label);
        view.setTypeface(font);
        view.setMinHeight(dp(48));
        view.setAllCaps(false);
        view.setOnClickListener(ignored -> action.run());
        return view;
    }

    private CheckBox check(String label, boolean checked) {
        CheckBox view = new CheckBox(this);
        view.setText(label);
        view.setTextColor(INK);
        view.setTypeface(font);
        view.setChecked(checked);
        view.setMinHeight(dp(48));
        return view;
    }

    private EditText field(String value, String hint, int lines, boolean localDigits) {
        EditText view = new EditText(this);
        view.setTextColor(INK);
        view.setHintTextColor(MUTED);
        view.setTextSize(14);
        view.setTypeface(font);
        view.setSingleLine(lines == 1);
        view.setMinLines(lines);
        view.setGravity(Gravity.TOP | Gravity.START);
        view.setHint(hint);
        view.setText(localDigits ? Deposit.fa(value) : value);
        if (localDigits) view.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable input) {
                String localized = Deposit.fa(input.toString());
                if (localized.contentEquals(input)) return;
                int cursor = view.getSelectionStart();
                input.replace(0, input.length(), localized);
                if (cursor >= 0) view.setSelection(Math.min(cursor, input.length()));
            }
        });
        return view;
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
}
