const { fa, ascii, normalizeSender, parse, format, target, money, defaultTemplate } = Forwardix;
const $ = id => document.getElementById(id);
const samples = {
  account: 'واریز پل۱۲۳٬۴۵۰٬۰۰۰\nمانده۷۰۰٬۰۱۰٬۰۰۳\n۰۵۰۹۰۴-۱۴:۴۳\n۱۰۰۰۰۰۴۳۲۱\nbki. ir',
  paya: 'واریز پایا ۳۲۱٬۰۰۰٬۰۰۰\nمانده۷٬۶۵۴٬۳۲۱٬۲۳۴\n۰۵۰۹۰۴-۱۹:۲۲\n۱۰۰۰۰۰۶۷۸۹\nbki. ir',
  card: 'واريز۵۴٬۳۲۰٬۰۰۰\nمانده۶۵۴٬۳۲۱٬۰۰۳\n۰۵۰۹۰۴-۱۵:۲۱\nکارت۲۴۶۸*\nbki. ir',
  resalat: '۱۰.۱۲۳۴۵۶۷.۱\n+۹۸٬۷۶۵٬۴۰۰\n۰۹/۰۴_۰۴:۱۴\nمانده: ۴٬۳۲۱٬۰۹۸٬۷۶۴',
  otp: 'بانک کشاورزی\nرمز پویا: ۴۸۱۱۲۷',
};
samples.unknown = samples.card.replace('۲۴۶۸', '۹۱۳۸');
const paths = {
  send:'<path d="M22 2 9 15M22 2l-5 20-5-9-9-5Z"/>', signal:'<path d="M3 19h2m2 0v-4m4 4v-7m4 7V8m4 0h3v11h-3z"/>',
  settings:'<path d="M4 7h16M4 17h16M9 4v6m6 4v6"/>', home:'<path d="m3 10 9-7 9 7v10h-6v-6H9v6H3z"/>',
  history:'<path d="M3 12a9 9 0 1 0 2-6L3 8m0-5v5h5m4-2v6l4 2"/>',
  download:'<path d="M12 3v12m-4-4 4 4 4-4M4 16v4h16v-4"/>', chat:'<path d="M4 5h16v11h-9l-5 4v-4H4zM8 9h8m-8 3h5"/>',
};
function putIcons() {
  document.querySelectorAll('[data-icon]').forEach(el => {
    el.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">' + paths[el.dataset.icon] + '</svg>';
  });
}
function load(key, fallback) {
  try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; }
}
const defaults = { sample:'account', sms:samples.account, balance:false, delayed:false, paused:false, receiving:true, sender:'', sampleSender:'', unit:'rial',
  bankName:'کشاورزی', bankColor:'', accountColor:'', accountId:'۱۰۰۰۰۰۴۳۲۱', cardId:'۲۴۶۸',
  accountAlias:'حساب نمونهٔ الف', cardAlias:'کارت نمونهٔ ب', group:'گروه آزمایشی واریزها',
  accountGroup:'', template:defaultTemplate, accent:'lime', feedback:'', notes:[], chatId:'' };
const state = { ...defaults, ...load('forwardix-preview', {}) };
let screen = 'home';
let noteTimer;
function notify(message) {
  const node = $('notice');
  node.textContent = message;
  node.hidden = false;
  clearTimeout(noteTimer);
  noteTimer = setTimeout(() => node.hidden = true, 3500);
}
function save() {
  try { localStorage.setItem('forwardix-preview', JSON.stringify(state)); }
  catch { notify('مرورگر اجازهٔ ذخیرهٔ تغییرات را نداد.'); }
}
const fields = { 'sender':'sender', 'sample-sender':'sampleSender', 'unit':'unit', 'bank-name':'bankName',
  'bank-color':'bankColor', 'account-color':'accountColor',
  'account-id':'accountId', 'card-id':'cardId', 'account-alias':'accountAlias', 'card-alias':'cardAlias',
  'group':'group', 'account-group':'accountGroup','template':'template', 'accent':'accent', 'feedback':'feedback' };
const escape = value => fa(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'})[c]);
function row(label, subtitle, value) {
  return '<div class="row"><div><b>' + escape(label) + '</b><small>' + escape(subtitle) + '</small></div><span class="credit">' + escape(value) + '</span></div>';
}
function depositCard(tx, aliases, latest = false) {
  return '<article class="receipt' + (latest ? '' : ' recent-receipt') + '">' +
    (latest ? '<span>آخرین واریز</span>' : '') + '<strong>' + escape(tx.amount) +
    ' <small>تومان</small></strong><p>' + escape(target(tx, aliases)) +
    '</p><p><bdi dir="ltr">' + escape(tx.date) + '</bdi> · ' + escape(tx.time) + '</p></article>';
}
function renderPhone(tx, unmatchedSender, aliases) {
  document.querySelectorAll('[data-screen]').forEach(button => button.setAttribute('aria-selected', button.dataset.screen === screen));
  const first = parse(samples.account, state.unit);
  const second = parse(samples.card, state.unit);
  const recent = row(target(second, aliases), second.time + ' · ارسال شده', second.amount + ' تومان') +
    row(target(first, aliases), first.time + ' · ارسال شده', first.amount + ' تومان');
  const summary = '<div class="phone-panel">' + row('جمع واریزهای ثبت‌شده', '۴ آذر ۱۴۰۵ · ۲ واریز آزمایشی',
    money(BigInt(first.rial) + BigInt(second.rial)) + ' تومان') + '</div>';
  if (screen === 'history') {
    $('phone-body').innerHTML = '<h3>تاریخچهٔ واریزها</h3><div class="phone-panel">' + recent + '</div><h3>خلاصهٔ روزانه</h3>' + summary;
  } else if (screen === 'settings') {
    $('phone-body').innerHTML = '<h3>ارسال به بله</h3><div class="phone-panel">' +
      '<button type="button" class="phone-link" data-connect><strong>اتصال به بات بله</strong><span>' +
      (state.chatId ? 'تنظیم آزمایشی ذخیره شده' : 'تنظیم نشده') + '</span></button>' +
      row(state.group || 'گروه پیش‌فرض', 'گروه مقصد', '') +
      '<label class="row phone-switch"><b>ارسال خودکار</b><input type="checkbox" data-phone-action="pause"' + (state.paused ? '' : ' checked') + '></label>' +
      '<label class="row phone-switch"><b>نمایش مانده</b><input type="checkbox" data-phone-action="balance"' + (state.balance ? ' checked' : '') + '></label></div>' +
      '<h3>سرشماره و حساب‌ها</h3><div class="phone-panel">' + row(state.bankName || 'نام بانک', state.sender || 'سرشماره وارد نشده', state.unit === 'rial' ? 'ریال' : 'تومان') +
      row(state.accountAlias || 'حساب', state.accountId, '') + row(state.cardAlias || 'کارت', state.cardId, '') + '</div>' +
      '<button type="button" class="phone-link phone-panel" data-edit-rules><strong>ویرایش حساب‌ها و قالب پیام</strong></button>';
  } else {
    const prior = [second, first].map(item => ({...item, date:'۱۴۰۵/۰۹/۰۳'}));
    $('phone-body').innerHTML = (tx ? depositCard(tx, aliases, true) :
      '<div class="phone-panel"><b>این پیام به گروه ارسال نمی‌شود.</b><small>' +
      (unmatchedSender ? 'فرستنده ثبت نشده است.' : 'الگوی واریز تشخیص داده نشد.') + '</small></div>') +
      '<h3>واریزهای قبلی</h3><div class="recent-receipts">' + prior.map(item => depositCard(item, aliases)).join('') + '</div>';
  }
}
function render() {
  const configuredSender = normalizeSender(state.sender);
  const sampleSender = normalizeSender(state.sampleSender);
  const unmatchedSender = !!sampleSender && sampleSender !== configuredSender;
  const tx = unmatchedSender ? null : parse(state.sms, state.unit, state.sample === 'resalat' ? {year:1405, month:9} : undefined);
  const aliases = { ['account:' + ascii(state.accountId.trim())]:state.accountAlias,
    ['card:' + ascii(state.cardId.trim())]:state.cardAlias };
  const accountColors = Object.fromEntries(Object.keys(aliases).map(key => [key, state.accountColor]));
  $('output').textContent = tx ? format(tx, { ...state, aliases, accountColors }) :
    unmatchedSender ? 'فرستندهٔ این پیامک با سرشمارهٔ ثبت‌شده مطابقت ندارد.' : 'برای این پیامک، اعلان واریز ساخته نمی‌شود.';
  $('copy').disabled = !tx;
  const group = tx && Object.hasOwn(aliases, tx.kind + ':' + tx.id) && state.accountGroup.trim() || state.group.trim();
  $('destination').textContent = tx && group ? fa('گروه مقصد: ' + group) : '';
  $('balance').checked = state.balance;
  $('send-toggle').setAttribute('aria-pressed', !state.paused);
  $('sms-toggle').setAttribute('aria-pressed', state.receiving);
  $('connection-summary').textContent = state.chatId
    ? fa('شناسهٔ گروه آزمایشی: ' + state.chatId) : 'برای پیش‌نمایش راه‌اندازی، فرم اتصال را باز کنید.';
  document.documentElement.style.setProperty('--accent', {lime:'#d9f582',blue:'#abd9ff',gold:'#f5d385'}[state.accent] || '#d9f582');
  renderPhone(tx, unmatchedSender, aliases);
}
function update() { save(); render(); }
function selectTab(key) {
  document.querySelectorAll('[data-tab]').forEach(button => {
    const active = button.dataset.tab === key;
    button.setAttribute('aria-pressed', active);
    $(button.dataset.tab).hidden = !active;
  });
}
function renderNotes() {
  $('notes').replaceChildren(...state.notes.map((note, index) => {
    const li = document.createElement('li');
    li.textContent = note + ' ';
    const remove = document.createElement('button');
    remove.type = 'button'; remove.className = 'quiet compact'; remove.textContent = 'حذف';
    remove.setAttribute('aria-label', 'حذف یادداشت ' + fa(index + 1));
    remove.addEventListener('click', () => { state.notes.splice(index, 1); save(); renderNotes(); });
    li.append(remove);
    return li;
  }));
}
for (const picker of document.querySelectorAll('[data-color-picker]')) {
  const choices = {red:'🔴 قرمز', orange:'🟠 نارنجی', yellow:'🟡 زرد', green:'🟢 سبز',
    blue:'🔵 آبی', purple:'🟣 بنفش', brown:'🟤 قهوه‌ای'};
  for (const [color, label] of Object.entries(choices)) picker.add(new Option(label, color));
}
for (const [id, key] of Object.entries(fields)) {
  $(id).value = state[key];
  $(id).addEventListener('input', () => {
    const el = $(id);
    const start = typeof el.selectionStart === 'number' ? el.selectionStart : null;
    state[key] = fa(ascii(el.value));
    if (el.value !== state[key]) {
      el.value = state[key];
      if (start !== null) el.setSelectionRange(start, start);
    }
    update();
  });
}
$('sample').value = state.sample;
$('sms').value = state.sms;
$('delayed').checked = state.delayed;
$('sample').addEventListener('change', () => {
  state.sample = $('sample').value;
  if (samples[state.sample]) $('sms').value = state.sms = samples[state.sample];
  update();
});
$('sms').addEventListener('input', () => {
  const input = $('sms');
  const start = input.selectionStart;
  input.value = state.sms = fa(ascii(input.value));
  input.setSelectionRange(start, start);
  $('sample').value = state.sample = 'custom';
  update();
});
for (const key of ['balance','delayed']) $(key).addEventListener('change', () => { state[key] = $(key).checked; update(); });
document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('click', () => selectTab(button.dataset.tab)));
document.querySelectorAll('[data-screen]').forEach(button => button.addEventListener('click', () => { screen = button.dataset.screen; render(); }));
$('send-toggle').addEventListener('click', () => {
  state.paused = !state.paused;
  update();
  notify(state.paused ? 'ارسال خودکار خاموش شد.' : 'ارسال خودکار روشن شد.');
});
$('sms-toggle').addEventListener('click', () => {
  state.receiving = !state.receiving;
  update();
  notify(state.receiving ? 'دریافت پیامک روشن شد.' : 'دریافت پیامک خاموش شد.');
});
$('phone-body').addEventListener('change', event => {
  if (event.target.dataset.phoneAction === 'pause') state.paused = !event.target.checked;
  else if (event.target.dataset.phoneAction === 'balance') state.balance = event.target.checked;
  else return;
  update();
  $('phone-body').querySelector('[data-phone-action="' + event.target.dataset.phoneAction + '"]')?.focus();
});
$('reset-template').addEventListener('click', () => { $('template').value = state.template = defaultTemplate; update(); });
document.addEventListener('click', event => {
  if (event.target.closest('[data-connect]')) {
    $('chat-id').value = fa(state.chatId);
    $('test-send').disabled = !state.chatId;
    $('bale-status').textContent = '';
    $('bale-dialog').showModal();
  }
  if (event.target.closest('[data-edit-rules]')) {
    selectTab('rules');
    $('sender').focus();
  }
});
$('chat-id').addEventListener('input', event => {
  const field = event.target;
  const start = field.selectionStart;
  field.value = fa(ascii(field.value));
  field.setSelectionRange(start, start);
  field.setCustomValidity('');
  $('test-send').disabled = field.value !== fa(state.chatId) || !state.chatId;
  $('bale-status').textContent = '';
});
$('bale-dialog').addEventListener('close', () => { $('bot-token').value = ''; });
$('bale-form').addEventListener('submit', event => {
  event.preventDefault();
  const field = $('chat-id');
  const id = ascii(field.value.trim()).replace(/^−/, '-');
  if (!/^-?[0-9]+$/.test(id)) {
    field.setCustomValidity('شناسهٔ گروه را با عدد وارد کنید.');
    field.reportValidity();
    return;
  }
  state.chatId = id;
  field.value = fa(id);
  $('bot-token').value = '';
  $('test-send').disabled = false;
  $('bale-status').textContent = 'تنظیم آزمایشی ذخیره شد.';
  save();
  $('connection-summary').textContent = fa('شناسهٔ گروه آزمایشی: ' + id);
  const phoneStatus = $('phone-body').querySelector('[data-connect] span');
  if (phoneStatus) phoneStatus.textContent = 'تنظیم آزمایشی ذخیره شده';
});
$('test-send').addEventListener('click', () => {
  $('bale-status').textContent = fa('شبیه‌سازی ارسال به گروه ' + state.chatId + ': Forwardix آمادهٔ ارسال اعلان واریز است.');
});
$('copy').addEventListener('click', async () => {
  try { await navigator.clipboard.writeText($('output').textContent); notify('متن کپی شد.'); }
  catch { notify('برای کپی، متن پیام را انتخاب کنید.'); }
});
$('save-note').addEventListener('click', () => {
  if (!state.feedback.trim()) return;
  state.notes.push(state.feedback.trim());
  $('feedback').value = state.feedback = '';
  save(); renderNotes(); notify('یادداشت ثبت شد.');
});
$('export').addEventListener('click', () => {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(new Blob([JSON.stringify(state, null, 2)], {type:'application/json'}));
  link.download = 'forwardix-preview.json'; link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
});
async function installFont(source) {
  const font = new FontFace('IRANSans', 'url("' + source + '")', {weight:'100 900'});
  await font.load();
  for (const old of document.fonts) if (old.family === 'IRANSans') document.fonts.delete(old);
  document.fonts.add(font);
}
const savedFont = load('forwardix-font', null);
if (savedFont) installFont(savedFont).catch(() => {});
putIcons();
renderNotes();
render();
