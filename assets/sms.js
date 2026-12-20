'use strict';
/* SMS expense suggestions.
   The Android shell reads spending SMS on the device, parses them, and hands
   drafts to this script through window.MasrofySms. Nothing is written until
   the user taps "أيوه، سجّله"; the message text itself never leaves the phone. */

const smsBridge = () => (window.MasrofySms && typeof window.MasrofySms.pending === 'function') ? window.MasrofySms : null;
const smsOnDevice = () => !!smsBridge();
function smsSettings() {
  if (!local.sms || typeof local.sms !== 'object') local.sms = { on: true, wallets: {}, cats: {} };
  if (!local.sms.wallets) local.sms.wallets = {};
  if (!local.sms.cats) local.sms.cats = {};
  return local.sms;
}
function smsOn() { return smsSettings().on !== false; }
function smsPerm() { try { return smsBridge() ? String(smsBridge().permission() || 'none') : 'none'; } catch { return 'none'; } }
function smsToggle() {
  const s = smsSettings(); s.on = s.on === false;
  if (!s.on) { try { smsBridge().setEnabled(false); } catch { } }
  else { try { smsBridge().setEnabled(true); } catch { } }
  persist(); render(); toast(s.on ? 'قراءة الرسائل مفتوحة' : 'قراءة الرسائل مقفولة');
}
function smsAsk() { try { smsBridge().requestPermission(); } catch { } setTimeout(() => render(), 800); }
function smsScan() {
  let n = 0;
  try { n = Number(smsBridge().scanBacklog(3)) || 0; } catch { }
  toast(n > 0 ? `لقيت ${fmt(n)} رسالة مصاريف` : 'مفيش رسايل مصاريف جديدة');
  setTimeout(smsPoll, 400);
}
function smsKey(d) { return `${(d.bank || d.sender || '').trim().toLowerCase()}:${d.last4 || ''}`; }
function smsSourceLabel(d) {
  const bank = (d.bank || '').trim();
  const last4 = (d.last4 || '').trim();
  if (d.source === 'wallet') return bank || 'محفظة إلكترونية';
  if (d.source === 'instapay') return `إنستاباي${last4 ? ' · ' + last4 : ''}`;
  if (last4) return `${bank || 'بطاقة'} · بطاقة ${last4}`;
  return bank || 'رسالة بنك';
}
function smsSuggestWallet(d) {
  const s = smsSettings(), key = smsKey(d);
  if (s.wallets[key] && accs.includes(s.wallets[key])) return s.wallets[key];
  const hay = `${d.bank || ''} ${d.merchant || ''}`.toLowerCase();
  const guess = accs.find(a => hay.includes(a.toLowerCase())) ||
    accs.find(a => /فودافون/.test(a) && /vodafone|فودافون/.test(hay)) ||
    accs.find(a => /إنستاباي|انستاباي|instapay/.test(a) && /instapay|إنستاباي/.test(hay)) ||
    accs.find(a => /كريدت|بطاقة|card/.test(a) && d.source === 'card') ||
    accs.find(a => /كاش|cash/.test(a) && d.source !== 'card');
  return guess || accs[0] || '';
}
function smsSuggestCat(d) {
  const s = smsSettings(), merchant = (d.merchant || '').trim().toLowerCase();
  if (merchant && s.cats[merchant] && categories().includes(s.cats[merchant])) return s.cats[merchant];
  const t = `${d.merchant || ''} ${d.bank || ''}`.toLowerCase();
  const rules = [
    [/أوبر|اوبر|تاكسي|بنزين|مترو|مواصلات|uber|careem|bolt|fuel|petrol/, 'مواصلات'],
    [/سوبر ?ماركت|هايبر|مطعم|كافيه|كوفي|عيش|بقالة|كارفور|سيف|بيم|خير|market|restaurant|cafe|food|grocery|carrefour|spinneys|seoudi|metro|starbucks|mcdonald|kfc|pizza|bakery/, 'أكل'],
    [/صيدلية|دكتور|مستشفى|معمل|pharmacy|clinic|hospital/, 'صحة'],
    [/انترنت|نت|كهربا|غاز|مياه|فاتورة|اشتراك|internet|electric|gas|water|bill/, 'فواتير'],
    [/جيم|gym|نادي/, 'جيم'],
    [/ملابس|مول|تسوق|shop|store|clothes|fashion|amazon|noon|jumia|shein/, 'تسوق'],
    [/مدرسة|تعليم|جامعة|school|course/, 'عائلة'],
  ];
  const hit = rules.find(([re]) => re.test(t));
  if (hit && categories().includes(hit[1])) return hit[1];
  return categories().includes('أخرى') ? 'أخرى' : (categories()[0] || '');
}
function smsConsume(id) { try { smsBridge().consume(String(id)); } catch { } }
function smsReject(id) { try { smsBridge().reject(String(id)); } catch { } }
function smsPending() {
  if (!smsBridge() || !smsOn()) return [];
  try { const list = JSON.parse(smsBridge().pending() || '[]'); return Array.isArray(list) ? list : []; } catch { return []; }
}
let smsCur = null, smsPick = { cat: '', wallet: '' }, smsOpenAt = 0;
function smsPoll() {
  if (!smsOnDevice() || !smsOn()) return;
  if ($('login') && !$('login').classList.contains('hidden')) return;
  if ($('sheet') && !$('sheet').classList.contains('hidden')) return;
  const list = smsPending();
  if (!list.length) return;
  if (Date.now() - smsOpenAt < 4000) return;
  smsOpen(list[0]);
}
function smsOpen(d) {
  if (!d || !(Number(d.amount) > 0)) return;
  smsCur = d; smsOpenAt = Date.now();
  smsPick = { cat: smsSuggestCat(d), wallet: smsSuggestWallet(d) };
  const when = [d.time, d.date].filter(Boolean).join(' · ');
  $('sheet').innerHTML = `<div class="sh smsSh">
    <div class="smsHead"><span class="smsBadge">رسالة مصروف</span><span class="hint">${esc(d.sender || '')}</span></div>
    <h3>صرفت كده؟</h3>
    <div class="smsAmount">${cash(Number(d.amount))}</div>
    <p class="smsFrom">${esc(smsSourceLabel(d))}</p>
    ${d.merchant ? `<p class="smsMerchant">${esc(d.merchant)}</p>` : ''}
    ${when ? `<p class="smsMeta"><bdi>${esc(when)}</bdi></p>` : ''}
    <label>تبع أنهي تصنيف؟</label>
    <div class="chips" id="smsCats"></div>
    <label>دفعت من أنهي حساب؟</label>
    <div class="chips" id="smsWallets"></div>
    <p class="hint">نص الرسالة ما بيطلعش من الموبايل. اللي بيتسجل هو المبلغ والتصنيف والحساب اللي انت أكدتهم.</p>
    <p class="err" id="smsErr" role="alert"></p>
    <div class="sf"><button class="btn" type="button" onclick="smsAccept()">أيوه، سجّله</button><button class="link" type="button" onclick="smsDecline()">لأ، مش مصروف</button></div>
  </div>`;
  $('sheet').classList.remove('hidden');
  smsChips();
}
function smsChips() {
  const cats = categories(), wallets = accs;
  $('smsCats').innerHTML = cats.map(c => `<button type="button" class="chip ${smsPick.cat === c ? 'on' : ''}" onclick="smsChoose('cat',${JSON.stringify(c)})">${esc(c)}</button>`).join('');
  $('smsWallets').innerHTML = wallets.map(w => `<button type="button" class="chip ${smsPick.wallet === w ? 'on' : ''}" onclick="smsChoose('wallet',${JSON.stringify(w)})">${esc(w)}</button>`).join('');
}
function smsChoose(kind, value) { smsPick[kind] = value; smsChips(); }
async function smsAccept(auto) {
  const d = smsCur; if (!d || spending) return;
  const amount = Number(d.amount); if (!(amount > 0)) return;
  const wallet = smsPick.wallet || accs[0], cat = smsPick.cat || categories()[0];
  if (!wallet) { $('smsErr').textContent = 'ضيف حساب الأول عشان أقدر أسجل.'; return; }
  const rec = { amount, note: String(d.merchant || smsSourceLabel(d)).slice(0, 120), account: wallet, category: cat, paid: true, spent_on: d.date || iso(new Date()) };
  spending = true;
  let createdId = null;
  try {
    if (demo) {
      createdId = Math.max(0, ...rows.map(r => Number(r.id) || 0)) + 1;
      rows.unshift({ ...rec, id: createdId });
      byNewest(rows);
    } else {
      const { data, error } = await sb.from('expenses').insert(rec).select('id').single();
      if (error) throw error;
      createdId = data ? data.id : null;
      await loadAll();
    }
    const st = smsSettings();
    st.wallets[smsKey(d)] = wallet;
    if (d.merchant) st.cats[String(d.merchant).trim().toLowerCase()] = cat;
    persist();
    smsConsume(d.id); smsCur = null; closeSheet(); render();
    if (auto) smsToastUndo('اتسجل من الرسالة', createdId);
    else toast('اتسجل من الرسالة');
  } catch {
    $('smsErr').textContent = 'المصروف ما اتسجلش. اتأكد من الاتصال وجرّب تاني.';
  } finally { spending = false; }
}
function smsToastUndo(text, id) {
  document.querySelector('.flash')?.remove();
  const el = document.createElement('output');
  el.className = 'flash smsFlash';
  el.setAttribute('role', 'status');
  el.append(document.createTextNode(text));
  if (id != null) {
    const b = document.createElement('button');
    b.type = 'button'; b.className = 'link'; b.textContent = 'تراجع';
    b.onclick = async () => {
      el.remove();
      try {
        if (demo) rows = rows.filter(r => r.id !== id);
        else { const { error } = await sb.from('expenses').delete().eq('id', id); if (error) throw error; await loadAll(); }
        render(); toast('اتشال');
      } catch { toast('مقدرتش أشيله. امسحه من الدفتر.'); }
    };
    el.append(b);
  }
  document.body.append(el);
  setTimeout(() => el.remove(), 9000);
}
window.masrofySmsYes = async function (id) {
  if (!smsOn()) return;
  // cold start from the notification: wait for the account data before saving
  for (let i = 0; i < 40 && !accs.length; i++) await new Promise(r => setTimeout(r, 250));
  const d = smsPending().find(x => String(x.id) === String(id));
  if (!d) return;
  const open = $('sheet') && !$('sheet').classList.contains('hidden');
  if (open && smsCur && String(smsCur.id) === String(id)) { await smsAccept(true); return; }
  if (open) return;
  smsCur = d;
  smsPick = { cat: smsSuggestCat(d), wallet: smsSuggestWallet(d) };
  await smsAccept(true);
};
function smsDecline() {
  const d = smsCur; smsCur = null; closeSheet();
  if (d) { smsReject(d.id); toast('تمام، مش هسألك عن الرسالة دي تاني'); }
}
window.masrofySmsDraft = function (json) {
  if (!smsOn()) return;
  try { smsOpen(JSON.parse(json)); } catch { }
};
window.masrofySmsPoll = function () { setTimeout(smsPoll, 60); };

const smsBaseSettings = settingsPanel;
settingsPanel = function () { return smsBaseSettings() + smsSettingsBlock(); };
function smsSettingsBlock() {
  const dev = smsOnDevice(), on = smsOn(), perm = smsPerm();
  const controls = dev
    ? `<div class="pair"><button class="tool" onclick="smsToggle()">${on ? 'قراءة الرسائل: مفتوحة' : 'قراءة الرسائل: مقفولة'}</button>${perm === 'granted'
      ? `<button class="tool" onclick="smsScan()">افحص رسايل آخر ٣ أيام</button>`
      : `<button class="tool" onclick="smsAsk()">اسمح بقراءة الرسائل</button>`}</div>
       ${perm === 'denied' ? '<p class="hint">الإذن مقفول من إعدادات الأندرويد. افتح إعدادات التطبيق واسمح بالرسائل.</p>' : ''}
       ${on && perm !== 'granted' ? '<p class="hint">مستني إذن الرسائل عشان يبدأ يقترح المصاريف.</p>' : ''}`
    : `<p class="hint">قراءة الرسائل بتشتغل جوه تطبيق الأندرويد بس. نزّل نسخة التطبيق الجديدة عشان تفتح.</p>`;
  return panel('bell', 'رسائل المصاريف', `<div class="stack">
    <p class="hint">مصاريفي بيقرا رسايل البنك وفودافون كاش وإنستاباي اللي بتوصل على الموبايل ده، ويسألك «صرفت كده؟» قبل ما يسجل أي مصروف. نص الرسالة ما بيطلعش من الموبايل، واللي بيتسجل هو المبلغ والتصنيف والحساب اللي انت أكدتهم.</p>
    ${controls}
    <p class="hint">لو قلت «لأ» على رسالة، مش هسألك عنها تاني. تقدر تقفل القراءة من هنا في أي وقت.</p>
  </div>`);
}

const smsBaseRender = render;
render = function () { smsBaseRender(); setTimeout(smsPoll, 40); };
window.addEventListener('load', () => setTimeout(smsPoll, 1200));
document.addEventListener('visibilitychange', () => { if (!document.hidden) setTimeout(smsPoll, 200); });
