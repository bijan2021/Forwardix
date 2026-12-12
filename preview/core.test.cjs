const { test } = require('node:test');
const assert = require('node:assert/strict');
const { parse, format, normalizeSender } = require('./core.js');

test('Iranian mobile aliases share an identity while bank short codes retain theirs', () => {
  for (const sender of ['+۹۸۹۱۲۳۴۵۶۷۸۹', '۰۰۹۸۹۱۲۳۴۵۶۷۸۹', '۰۹۱۲۳۴۵۶۷۸۹']) {
    assert.equal(normalizeSender(sender), '09123456789');
  }
  assert.equal(normalizeSender('۳۰۰۰۱۲۳'), '3000123');
  assert.equal(normalizeSender('+۹۸۳۰۰۰۱۲۳'), '+983000123');
  assert.equal(normalizeSender('۰۰۹۸۳۰۰۰۱۲۳'), '00983000123');
  assert.equal(normalizeSender('+۹۸۲۱۲۳۴۵۶۷۸۹'), '+982123456789');
  assert.equal(normalizeSender('09123456780'), '09123456780');
  assert.equal(normalizeSender('BANK'), 'BANK');
});

test('formats a masked card deposit and preserves exact rial balance', () => {
  const sms = 'واريز۵۴,۳۲۰,۰۰۰\nمانده654,321,003\n050904-15:21\nکارت2468*\nbki.ir';
  const tx = parse(sms, 'rial');
  assert.equal(tx.amount, '۵٬۴۳۲٬۰۰۰');
  assert.equal(tx.balance, '۶۵٬۴۳۲٬۱۰۰٫۳');
  assert.equal(tx.date, '۱۴۰۵/۰۹/۰۴');
  assert.match(format(tx, { aliases: {}, balance: false }), /به کارت ۲۴۶۸\*/u);
  assert.doesNotMatch(format(tx, { aliases: {}, balance: false }), /مانده/u);
  assert.match(format(tx, { aliases: { 'card:2468': 'کارت نمونهٔ ب' }, balance: true }), /به کارت نمونهٔ ب/u);
  assert.doesNotMatch(format(tx, { aliases: { 'card:2468': 'کارت نمونهٔ ب' } }), /۲۴۶۸/u);
});

test('detects only positive Resalat deposits and uses the receipt year', () => {
  const sms = '10.1234567.1\n+98,765,400\n09/04_04:14\nمانده: 4,321,098,764';
  const receipt = { year: 1405, month: 9 };
  const tx = parse(sms, 'rial', receipt);
  assert.equal(tx.amount, '۹٬۸۷۶٬۵۴۰');
  assert.equal(tx.balance, '۴۳۲٬۱۰۹٬۸۷۶٫۴');
  assert.equal(tx.date, '۱۴۰۵/۰۹/۰۴');
  assert.match(format(tx), /به حساب ۱۰\.۱۲۳۴۵۶۷\.۱/u);
  assert.equal(parse(sms.replace('+98', '-98'), 'rial', receipt), null);
  assert.equal(parse(sms.replace('09/04', '12/29'), 'rial', { year: 1405, month: 1 }).date, '۱۴۰۴/۱۲/۲۹');
});

test('accepts Pol deposits and toman inputs and ignores OTP and withdrawal', () => {
  const sms = 'واریز پل123,450,000\nمانده700,010,003\n050904-14:43\n1000004321\nbki. ir';
  assert.equal(parse(sms).amount, '۱۲٬۳۴۵٬۰۰۰');
  assert.equal(parse(sms, 'toman').amount, '۱۲۳٬۴۵۰٬۰۰۰');
  assert.equal(parse('رمز پویا برای واریز 123456'), null);
  assert.equal(parse(sms.replace('واریز پل', 'برداشت')), null);
  assert.equal(parse(sms.replace('123,450,000', '123,45,000')), null);
});

test('accepts bank deposits independent of their transfer label', () => {
  const sms = 'واریز پایا 321,000,000\nمانده7,654,321,234\n050904-19:22\n1000006789\nbki. ir';
  for (const type of ['پایا', 'پل', 'ساتنا', 'بین بانکی', '']) {
    const tx = parse(sms.replace('پایا', type));
    assert.equal(tx?.amount, '۳۲٬۱۰۰٬۰۰۰', type);
    assert.equal(tx.date, '۱۴۰۵/۰۹/۰۴');
  }
  for (const type of ['پایا ناموفق', 'پایای لغوشده', 'پایا برگشتی']) {
    assert.equal(parse(sms.replace('پایا', type)), null, type);
  }
});

test('places the marker on the date line with account color taking priority', () => {
  const tx = parse('واریز54320000\n050904-15:21\nکارت2468*');
  assert.match(format(tx, { bankColor:'blue' }), /^\u200Fتاریخ:[^\n]+🔵\n/u);
  assert.match(format(tx, { bankColor:'blue', accountColors:{'card:2468':'green'}, delayed:true }), /^\u200Fتاریخ:[^\n]+🟢\n/u);
  assert.match(format(tx, { bankColor:'blue', accountColors:{'card:2468':'none'} }), /^تاریخ/u);
  assert.match(format(tx), /^تاریخ/u);
});
