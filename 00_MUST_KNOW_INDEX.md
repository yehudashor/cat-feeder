# מה חייבים לדעת על הפרויקט

**מה זה:** אפליקציית אנדרואיד בעברית למאכיל החתולים של יהודה, פורק של `RYKK77/feeder`. המאגר: `yehudashor/cat-feeder`.

## קבצים קריטיים
- `FeederAndroid/assets/plan.js`: פענוח ובנייה של לוח הארוחות. כאן נמצאות ההנחות שעוד לא אומתו.
- `FeederAndroid/assets/index.html`: כל המסכים.
- `FeederAndroid/src/com/yehudashor/catfeeder/Tuya.java`: החתימה מול `Tuya`, הצפנת קובץ ההגדרות, פקודת ההאכלה.
- `FeederAndroid/src/com/yehudashor/catfeeder/History.java`: היומן.
- `FeederAndroid/test/`: בדיקות. `npm test`.
- `.github/workflows/release.yml`: בנייה, חתימה ושחרור על תגית.
- `README.md`: רשימת היכולות, ומה נבדק על המאכיל האמיתי.

## החלטות
- בסיס: `feeder` ולא `Hive`, כי הוא קטן ועצמאי.
- המאכיל מקבל `feed_publish` ו-`schedule` דרך `/v2.0/cloud/thing/{id}/shadow/properties/issue`, לא את הפקודות של המקור.
- מרכז הנתונים: מרכז אירופה. מזהה המכשיר לא נשמר במאגר, כי המאגר ציבורי.
- אין חלונות מערכת (`confirm`), כדי שלא תופיע אנגלית. מחיקה נעשית בשתי נגיעות.
- חתימה במפתח משלה (טביעה `e8f71265…3ab2`), לא במפתח של `cattaste-pro`. יהודה אישר ב-28.12.2026. המפתח שמור כסודות במאגר.

## הצעד הבא
ראה `OPEN.md`.
