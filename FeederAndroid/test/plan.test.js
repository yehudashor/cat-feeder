// node FeederAndroid/test/plan.test.js
const assert = require("assert");
const { decodePlan, encodePlan, parseTimes } = require("../assets/plan.js");
const real = "7f11370100000007f1237010000000";            // read from the feeder, 2026-12-28
const p = decodePlan(real);
assert.deepStrictEqual(p.map(m => [m.hour, m.minute, m.portions, m.enabled, m.days.length]), [[11, 37, 1, false, 7], [12, 37, 1, false, 7]]);
assert.strictEqual(encodePlan(p), real);                    // untouched meals go back byte for byte
const other = "7f04000210000007f06300110000007f11000100000007f16000210000007f2330010000000"; // another Furpipi (tuya-local #5311)
assert.strictEqual(encodePlan(decodePlan(other)), other);
assert.strictEqual(encodePlan([{ days: [0], hour: 7, minute: 5, portions: 2, enabled: true }]), "400705021000000");
assert.deepStrictEqual(decodePlan("400705021000000")[0].days, [0]);
assert.strictEqual(decodePlan("").length, 0);
assert.throws(() => decodePlan("7f1137"));
assert.throws(() => decodePlan("7f25370100000zz"));
assert.throws(() => encodePlan([{ days: [], hour: 7, minute: 0, portions: 1, enabled: true }]));
assert.throws(() => encodePlan([{ days: [0], hour: 7, minute: 0, portions: 10, enabled: true }]));
assert.deepStrictEqual(parseTimes("07:00, 12.30 19 25:00"), [{ hour: 7, minute: 0 }, { hour: 12, minute: 30 }, { hour: 19, minute: 0 }]);
assert.deepStrictEqual(parseTimes("0700 1230"), []);            // no guessing
console.log("ok");
