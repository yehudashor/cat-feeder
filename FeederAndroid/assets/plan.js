"use strict";
// The feeder's `schedule` property: 15 characters a meal, read on Yehuda's Furpipi 8L on 2026-12-28:
//   [2 hex: weekday mask][2: hour][2: minute][2: portions][1: on/off][6: unknown, kept exactly as it came]
// shortcut: weekday bits assumed Monday = 0x40 … Sunday = 0x01 (as in Tuya's meal_plan) and never seen on
// this feeder with a single day; verify with one Monday-only meal before trusting per-day meals.
const REC = 15, REST = "000000", MAX_MEALS = 15, MAX_PORTIONS = 9;
// shortcut: portions of two digits (decimal or hex?) were never seen on the feeder; raise MAX_PORTIONS after one is read back
const bit = d => 1 << (6 - d);                      // d: 0 = Monday … 6 = Sunday
function decodePlan(s) {
  s = s || "";
  if (s.length % REC || /[^0-9a-f]/i.test(s)) throw new Error("לוח הארוחות במאכיל במבנה לא מוכר");
  const out = [];
  for (let i = 0; i < s.length; i += REC) {
    const r = s.slice(i, i + REC), mask = parseInt(r.slice(0, 2), 16);
    const m = { days: [0, 1, 2, 3, 4, 5, 6].filter(d => mask & bit(d)), hour: +r.slice(2, 4), minute: +r.slice(4, 6),
                portions: +r.slice(6, 8), enabled: r[8] === "1", rest: r.slice(9) };
    if (!/^\d{7}$/.test(r.slice(2, 9)) || m.hour > 23 || m.minute > 59 || mask > 0x7f) throw new Error("לוח הארוחות במאכיל במבנה לא מוכר");
    out.push(m);
  }
  return out;
}
function encodePlan(list) {
  if (list.length > MAX_MEALS) throw new Error(`אפשר עד ${MAX_MEALS} ארוחות`);
  const p2 = n => String(n).padStart(2, "0");
  return list.map(m => {
    const mask = [...new Set(m.days)].reduce((a, d) => a | bit(d), 0);
    if (!mask || !(m.hour >= 0 && m.hour <= 23) || !(m.minute >= 0 && m.minute <= 59) || !(m.portions >= 1 && m.portions <= MAX_PORTIONS))
      throw new Error("יש ארוחה לא תקינה");
    return mask.toString(16).padStart(2, "0") + p2(m.hour) + p2(m.minute) + p2(m.portions) + (m.enabled ? "1" : "0") + (m.rest || REST);
  }).join("");
}
const byTime = (a, b) => a.hour * 60 + a.minute - b.hour * 60 - b.minute;
// "07:00, 12:30 19" -> [{hour, minute}], bad pieces are dropped
function parseTimes(text) {
  return (text.match(/(?<!\d)\d{1,2}(?:[:.]\d{2})?(?![\d:.])/g) || []).map(t => { const [h, m = 0] = t.split(/[:.]/).map(Number); return { hour: h, minute: m }; })
    .filter(t => t.hour <= 23 && t.minute <= 59);
}
if (typeof module !== "undefined") module.exports = { decodePlan, encodePlan, byTime, parseTimes };
