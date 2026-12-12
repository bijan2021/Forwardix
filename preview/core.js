const Forwardix = (() => {
  const digits = '۰۱۲۳۴۵۶۷۸۹';
  const markers = {red:'🔴', orange:'🟠', yellow:'🟡', green:'🟢', blue:'🔵', purple:'🟣', brown:'🟤'};
  const fa = value => String(value).replace(/[0-9]/g, n => digits[Number(n)]);
  const ascii = value => String(value).replace(/[۰-۹٠-٩]/g, n => String(n.charCodeAt(0) & 15));
  function normalizeSender(value) {
    const sender = ascii(value).trim();
    const mobile = /^(?:\+98|0098)(9[0-9]{9})$/.exec(sender);
    return mobile ? '0' + mobile[1] : sender;
  }
  const defaultTemplate = 'تاریخ: {تاریخ}\nساعت: {ساعت}\n\nواریز {مبلغ} تومان\nبه {مقصد}\nمانده: {مانده} تومان\nشماره پیگیری: {پیگیری}\n{تاخیر}';
  function amount(value, unit) {
    const clean = value.replaceAll('٬', ',');
    if (!/^(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)$/.test(clean)) return null;
    const n = BigInt(clean.replaceAll(',', ''));
    return unit === 'toman' ? n * 10n : n;
  }
  function money(rial) {
    const whole = new Intl.NumberFormat('fa-IR').format(rial / 10n);
    return rial % 10n ? whole + '٫' + fa(rial % 10n) : whole;
  }
  function receiptDate() {
    const parts = new Intl.DateTimeFormat('fa-IR-u-nu-latn', { year:'numeric', month:'numeric', timeZone:'Asia/Tehran' }).formatToParts();
    return Object.fromEntries(parts.filter(p => p.type === 'year' || p.type === 'month').map(p => [p.type, Number(p.value)]));
  }
  function parse(sms, unit = 'rial', receipt) {
    const lines = ascii(sms).replace(/[يى]/g, 'ی').replace(/ك/g, 'ک')
      .replace(/[\u061c\u200e\u200f]/g, '').split(/\r?\n/).map(s => s.trim()).filter(Boolean);
    if (lines.some(line => /(?:رمز|OTP|کد\s*ت[اأ]یید)/iu.test(line))) return null;
    const balanceLine = lines.find(line => line.startsWith('مانده'));
    const balanceText = /^مانده\s*[:：]?\s*([0-9,٬]+)(?:\s*(?:ریال|تومان))?$/.exec(balanceLine ?? '');
    const balance = balanceText ? amount(balanceText[1], unit) : null;
    const deposit = /^واریز\s*[:：]?\s*(?:([\p{L}\u200c]{1,30}(?:\s+[\p{L}\u200c]{1,30}){0,4})\s*)?[:：]?\s*([0-9,٬]+)(?:\s*(?:ریال|تومان))?$/u.exec(lines[0] ?? '');
    let year, month, day, hour, minute, id, mask = '', kind = 'account', credited;
    if (deposit) {
      if (/ناموفق|نشد|لغو|ابطال|برگشت|رد[\s\u200c]*شد|عدم[\s\u200c]*واریز/u.test(deposit[1] ?? '')) return null;
      const stamp = lines.findIndex(line => /^\d{6}-\d{2}:\d{2}$/.test(line));
      const date = /^(\d{2})(\d{2})(\d{2})-(\d{2}):(\d{2})$/.exec(lines[stamp] ?? '');
      const destination = /^(?:(کارت|حساب)\s*[:：]?\s*)?([0-9]{4,20})(\*+)?$/.exec(lines[stamp + 1] ?? '');
      if (!date || !destination) return null;
      [, year, month, day, hour, minute] = date;
      year = '14' + year;
      id = destination[2];
      mask = destination[3] ?? '';
      kind = destination[1] === 'کارت' ? 'card' : 'account';
      credited = amount(deposit[2], unit);
    } else {
      const credit = /^\+\s*([0-9,٬]+)(?:\s*(?:ریال|تومان))?$/.exec(lines[1] ?? '');
      const stamp = /^(\d{2})\/(\d{2})_(\d{2}):(\d{2})$/.exec(lines[2] ?? '');
      if (!/^[0-9]+(?:\.[0-9]+){2,3}$/.test(lines[0] ?? '') || !credit || !stamp || balance === null) return null;
      [, month, day, hour, minute] = stamp;
      const received = receipt ?? receiptDate();
      year = received.year - (+month === 12 && received.month === 1 ? 1 : 0);
      id = lines[0];
      credited = amount(credit[1], unit);
    }
    if (credited === null || credited === 0n || +month < 1 || +month > 12 || +day < 1
        || +day > (+month > 6 ? 30 : 31) || +hour > 23 || +minute > 59) return null;
    const reference = lines.map(line => /^(?:شماره|کد)?\s*پیگیری\s*[:：]?\s*([0-9]+)$/.exec(line)).find(Boolean);
    return { date: fa(year + '/' + month + '/' + day), time: fa(hour + ':' + minute),
      amount: money(credited), rial: String(credited), balance: balance === null ? '' : money(balance),
      id, mask, kind,
      reference: reference ? fa(reference[1]) : '' };
  }
  function target(tx, aliases) {
    return aliases?.[tx.kind + ':' + tx.id]?.trim() ||
      (tx.kind === 'card' ? 'کارت ' : 'حساب ') + fa(tx.id + tx.mask);
  }
  function format(tx, opts = {}) {
    const fields = { تاریخ: '\u2066' + tx.date + '\u2069', ساعت: tx.time, مبلغ: tx.amount, مقصد: target(tx, opts.aliases), مانده: opts.balance ? tx.balance : '',
      پیگیری: tx.reference, تاخیر: opts.delayed ? 'ارسال با تأخیر' : '' };
    const message = fa((opts.template || defaultTemplate).split('\n').filter(line =>
      !['مانده', 'پیگیری', 'تاخیر'].some(key => line.includes('{' + key + '}') && !fields[key]))
      .map(line => line.replace(/\{([^}]+)\}/g, (token, key) => fields[key] ?? token)).join('\n').trim());
    const color = opts.accountColors?.[tx.kind + ':' + tx.id] || opts.bankColor;
    if (!message || !Object.hasOwn(markers, color)) return message;
    return message.replace(/^[^\n]+/u, line => '\u200F' + line + '\u2003' + markers[color]);
  }
  return { fa, ascii, normalizeSender, parse, format, money, target, defaultTemplate };
})();
if (typeof module !== 'undefined') module.exports = Forwardix;
