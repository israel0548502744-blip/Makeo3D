# Sculpzy Lab: כל מה שצריך לדעת כדי להמשיך (קובץ ידע לסשן הבא)

> סשן חדש של Claude: קרא את הקובץ הזה לפני כל דבר אחר. הוא מרכז את כל מה שנעשה ונאמר בעבודה על Sculpzy Lab עד 2026-12-16.
> כללי העבודה הכלליים של הריפו נמצאים ב-`CLAUDE.md` וב-`docs/HANDOFF.md`, והם חלים גם כאן, חוץ ממה שכתוב כאן אחרת.

## 1. מה זה ולמה

- **המטרה של המשתמש (ישראל):** אפליקציה **מתחרה ל-Tripo**. היא בנויה על הקוד של Sculpzy, אבל מריצה מודלים פתוחים של יצרנים אחרים, ובודקת אם הם רצים על ה-NPU של הטלפון.
- **הטלפון:** Galaxy S25 Ultra, שבב Snapdragon 8 Elite (SM8750), עם NPU מסוג Hexagon HTP.
- **הקוד:** ריפו פרטי `israel0548502744-blip/Makeo3D`, בענף `sculpzy-model-swap`. הענף יצא מ-`ccr-755aee2e-0wbwnj` (build 113) ולא מוזג. אין PR, ולא דוחפים ל-main או לענף הראשי.
- **אפליקציה נפרדת:**
  - בניות github מהענף הזה הן `com.triposr.mobile.lab`, בשם "Sculpzy Lab" (`BuildConfig.LAB`). הן מותקנות לצד Sculpzy ולא במקומה.
  - בדיקת העדכונים בתוך האפליקציה כבויה בהן.
  - כל בנייה יוצאת כ-prerelease ב-`makeo3d-public`.
- **המאגר של Clayra (מ-2026-12-16, 23:31Z):** כש-Actions במאגרים הפרטיים נחסם בגלל חיוב, המשתמש פתח מאגר ציבורי ריק `israel0548502744-blip/clayra`, ובסוף הוא יהפוך אותו לפרטי. דחפנו אליו קומיט אחד נקי (7a966ca) מתוך `git archive` של הענף הזה, בלי ה-workflows של Makeo3D, בלי `triposr.jks` ובלי ה-signingConfig `test`. `.github/workflows/build-clayra.yml` בונה בכל push ל-main ומפרסם release `clayra-N` עם `Clayra.apk` (N = 124 + מספר הריצה). קישור: `https://github.com/israel0548502744-blip/clayra/releases/download/clayra-N/Clayra.apk`. כשהמאגר יהיה פרטי, הקישור יפסיק לעבוד בלי התחברות, ובמאגר פרטי חוזרת מכסת הדקות של החשבון.
- **SF3D מתפרסם מהמאגר clayra (מ-2026-12-16, 23:55Z):** release `sf3d-v1` (prerelease) ב-`israel0548502744-blip/clayra`, 30 קבצים, 2,311,190,334 בתים: רק מה שהאפליקציה מורידה (גרפים מהודרים ל-SM8750, config, ה-bin-ים, `sf3d_LICENSE.md`, `sf3d_NOTICE.txt`, הדוח). איך זה עלה בלי סוד: הקבצים נדחפו לענף זמני `sf3d-upload` מחולקים לחלקים של 90MB, ו-`publish-sf3d.yml` שבענף איחד אותם, בדק גודל ו-SHA-256 מול `manifest.txt`, פרסם עם `GITHUB_TOKEN` ומחק את הענף (ריצה 49935321570). אם המאגר יהפוך לפרטי, ההורדה ממנו תיפסק: לפני כן צריך להעתיק את `sf3d-v1` ל-makeo3d-public (publish-packs-public כבר מכיל את `sf3d-v1`), והאפליקציה תמצא אותו שם קודם.
- **ספריות ה-NPU (QNN):** נמצאות בתוך ה-APK (`qnn-runtime` 2.51.0 ו-ORT QNN), כולל `libQnnHtpV79Skel.so` של SM8750. "חבילת NPU" במסך של Sculpzy היא הגרפים המהודרים של TripoSR בלבד, ולכן היא לא מופיעה ב-Clayra. ב-Hunyuan וב-SF3D הגרפים המהודרים הם חלק מהחבילה של המודל.
- **Clayra (מ-2026-12-16, 22:35Z):** המשתמש ביקש שהאפליקציה תהיה נפרדת באמת: חתימה אחרת, שם שאנחנו ממציאים ותמונה אחרת. מקומיט ed0b0ab:
  - `applicationId` של flavor github הוא `com.clayra.app` (במקום `com.triposr.mobile.lab`), וה-namespace בקוד נשאר `com.triposr.mobile`.
  - חתימה: `android/keystore/clayra.jks` (סיסמה וכינוי `clayra`), מפתח בדיקה ציבורי כמו `triposr.jks`, אבל אחר ממנו. לעולם לא לחנות.
  - שם: `APP_NAME` ב-`Services.kt` (Clayra ב-LAB, Sculpzy ב-play) בכל מקום שהמשתמש רואה, ו-`app_name` ב-`app/src/github/res/values/strings.xml`.
  - אייקון ולוגו: `app/src/github/res/drawable/` (גוש חימר עם פאות, כתום-טרקוטה). תצוגה מקדימה: `/mnt/project-files/sculpzy-lab/clayra-icon.png`.
  - `stress.sh` מריץ את `com.clayra.app`. Sculpzy Lab 124 שמותקנת לא תתעדכן ל-Clayra: זו אפליקציה אחרת.
  - המשתמש מתכנן בהמשך שתי אפליקציות: אישית עם כל המודלים, ולמכירה רק עם מודלים שמותרים מסחרית.
- **החלטת המשתמש מ-2026-12-16:** TripoSR ו-TripoSG **לא** נמצאים ב-Lab. הם המוצר של Tripo, וזו אפליקציה שמתחרה בו. ב-Lab יש רק את המודלים המתחרים, עם משבצת לכל אחד. הקוד שלהם נשאר בענף, כי Sculpzy הרגילה צריכה אותו. ב-Lab הוא פשוט לא מוצג (`Generator.inThisApp`).

## 2. המודלים

| מודל | יצרן | מצב | רישיון |
|---|---|---|---|
| **Hunyuan3D-2mini** | Tencent | החבילה בנויה, עם תיקון ההתאמה לקוד המקורי. כל 11 החלקים נמצאים ב-makeo3d-public (`hunyuan-mini-v1`). רשת הייחוס על המעבד מוציאה צורה נקייה. **לא נמדד בטלפון.** | Tencent Hunyuan 3D 2.0 Community License. לא חל באיחוד האירופי, בבריטניה ובדרום קוריאה. מעל מיליון משתמשים בחודש צריך רישיון נפרד. |
| **Stable Fast 3D (SF3D)** | Stability AI | הקוד מוכן: ייצוא, קומפילציה ל-NPU ומריץ שרשרת באפליקציה. **אין משקלים**, כי צריך לאשר את הרישיון ב-Hugging Face ולשים את הסוד `HF_TOKEN`. בדיקה עם משקלים אקראיים קומפלה את כל 8 הגרפים ל-NPU. | Stability AI Community License. חינם עד הכנסה של מיליון דולר בשנה, וצריך הרשמה וקרדיט "Powered by Stability AI". |
| TripoSR, TripoSG | Tripo/VAST | **לא ב-Lab.** הם נשארו ב-Sculpzy הרגילה, ומשמשים קנה מידה להשוואה: TripoSR כ-5 שניות (מהיר) ו-17 שניות (MAX), TripoSG כ-95 שניות. | MIT |

- המשתמש אישר ב-2026-12-15 לפרסם את שתי החבילות למרות שהרישיונות שלהן אינם MIT/Apache/BSD. הן מתפרסמות יחד עם קבצי הרישיון שלהן. זה חריג לכלל הרישיונות שב-`CLAUDE.md`, ונכון לענף הזה בלבד.
- ראיות הרישיון נמצאות ב-`docs/legal-evidence/2026-12-15_*`.
- מודלים אחרים שנבדקו ונפסלו מפורטים ב-`docs/legal-evidence/2026-12-15_competitor-models.md`.
- Neodragon ו-MobileWan שייכים לערוץ אחר ולא לעבודה הזו.

### רישיונות וזכויות יוצרים ב-Clayra (2026-12-17)

מה נמצא באפליקציה (רק בטעם `github`, דורס את הקבצים של `main`):
- `app/src/github/assets/third_party_licenses.txt`: כל רכיב עם רישיון וקישור, הצהרת "לא קשורים" ל-Tencent ול-Stability, "Powered by Stability AI", קבצי ה-Notice, והנוסח המלא של רישיון Tencent (כולל נספח A) ושל רישיון Stability. המסך: הגדרות ← משפטי ← רישיונות קוד פתוח (עם `qnn_NOTICE.txt` בסוף).
- `app/src/github/assets/legal/terms_{he,en}.txt`: תנאי השימוש עם סעיף 6 "מודלים של צד שלישי": קישור להורדת כל רישיון, ושורות מחייבות לפי 5(a)/5(b) של Tencent (מדיניות שימוש, איסור לשפר מודל אחר עם תוצרים, לא באיחוד האירופי/בריטניה/קוריאה, סימון תוכן כנוצר במכונה) ושל Stability (AUP, איסור ליצור או לשפר מודל יסודי), וגם Qualcomm (בלי הנדסה לאחור, פיקוח יצוא).
- `TERMS_VERSION` = 5 ב-Clayra (4 ב-Sculpzy), כדי שמשתמשי Clayra יאשרו שוב. בחלון ההסכמה הראשון של Clayra יש שורה נוספת על הרישיונות.
- שורת הרישיון של Hunyuan במסך המודלים כוללת "not affiliated with or endorsed by Tencent".
- חסימת האזורים חלה רק על `Family.DIFFUSION` (Hunyuan, TripoSG). SF3D אינו חסום, כי רישיון Stability עולמי.

מה כל רישיון מתיר:
| רכיב | אפליקציה אישית | אפליקציה למכירה |
|---|---|---|
| Hunyuan3D-2mini | מותר, חוץ מאיחוד אירופי/בריטניה/קוריאה | מותר בלי תשלום, אותם אזורים. מעל מיליון משתמשים פעילים בחודש צריך רישיון מ-Tencent. חובה: עותק רישיון, Notice, שם משפטי מלא של הספק בתנאים, "לא קשורים ל-Tencent", כללי 5(a)/5(b) בתנאים |
| Stable Fast 3D | מותר חינם (לא מסחרי) | מותר רק אחרי הרשמה ב-stability.ai/community-license, ועד הכנסה שנתית של מיליון דולר מכל מקור. חובה: עותק רישיון, Notice, "Powered by Stability AI" |
| DINOv2, u2netp/rembg, Real-ESRGAN, MobileSAM, Depth Anything V2 Small | מותר | מותר (Apache/MIT/BSD) עם קרדיט ונוסח רישיון |
| ISNet (DIS) | מותר | סיכון: הקוד Apache, אבל המשקלים אומנו על DIS5K שמותר לשימוש לא מסחרי. להחליף לפני מכירה |
| Depth Anything V2 Base/Large | מותר | אסור (CC-BY-NC). באפליקציה רק Small |
| ONNX Runtime, ZXing, AndroidX, Kotlin, coroutines, Rubik | מותר | מותר, עם הודעות |
| ספריות QNN של Qualcomm | מותר | מותר להפיץ בתוך האפליקציה כקוד מכונה בלבד, עם ההודעות, בלי הנדסה לאחור, לפי חוקי יצוא |

פתוח: השם המשפטי המלא של הספק (נדרש ב-3(e) של Tencent) עוד לא בתנאים. לא להמציא, לשאול את המשתמש.

## 3. חבילת ה-NPU ושיטת החלוקה לחלקים

- **ריצה על המכשיר:** ONNX Runtime 1.29.0 עם `onnxruntime-android-qnn` ו-QNN runtime 2.51.0, דרך QNN Execution Provider.
- **הקומפילציה ל-NPU נעשית מראש ב-CI ולא בטלפון.** כל חלק יוצא כזוג קבצים, `X_sm8750_ctx.onnx` ו-`X_sm8750_ctx_qnn.bin` (context binary). כך הטלפון לא מקמפל כלום, והטעינה מהירה.
- **החלוקה לחלקים:** כמו ב-TripoSG, רשת גדולה מחולקת לכמה גרפים, וכל אחד מהם נכנס בזיכרון של ה-HTP:
  - TripoSG: 7 חלקי DiT.
  - Hunyuan: DINOv2-giant ב-5 חלקים, DiT ב-4 חלקים (int8 w8a16), ו-VAE ב-2 חלקים (kv, query). בסך הכל 11 גרפים.
  - SF3D: 8 גרפים, עם `encoder_parts` ב-`sf3d_config.json`.
- **תמיד מצמידים `onnxruntime==1.29.0` בייצוא.** `onnxruntime-qnn` 2.7.0 מושך ORT 1.32, שכותב IR 14, ו-ORT 1.29 בטלפון לא פותח אותו.
- **מדריכים:** מדריך כללי למודל חדש ב-`docs/NPU_NEW_MODELS.md`. בדיקת אופרטורים ב-`convert/npu_op_probe.py`. קומפילציה ב-`convert/compile_npu.py`.
- **בקוד:**
  - `NpuPack.chip()` מחזיר את השבב (null בטלפון בלי NPU מתאים).
  - `SgEngine` מריץ את מודלי הדיפוזיה (TripoSG ו-Hunyuan) לפי הקובץ `*_config.json` של החבילה.
  - `TripoEngine.encodeParts()` מריץ את השרשרת של SF3D.

## 4. Hunyuan3D-2mini: פרטים והתיקון

- **ייצוא:** `convert/export_hunyuan_mini.py`, קוונטיזציה ב-`convert/quantize_hunyuan_mini.py`, והמודל עצמו (כתיבה מחדש שלנו) ב-`convert/hn_model.py`. ה-workflow הוא `build-hunyuan-mini.yml`.
- **החבילה:** קבצי `hn_*`, וההגדרות ב-`hn_config.json`. ה-release הוא `hunyuan-mini-v1`, בריפו הפרטי ובעותק בציבורי.
- **איך הוא רץ:**
  - הכוונה (CFG): הענף "בלי תמונה" מקבל cond של אפסים.
  - הזמן רץ מ-0 ל-1: `sigmas = linspace(0,1,n)` ואחריו 1, ובכל צעד `lat += (s[i+1]-s[i])*v`. הצעד האחרון לא רץ.
  - בין חלקי ה-DiT עוברים img/txt/vec, ופלט בשם n נכנס לקלט `n_in`.
- **הבאג שתוקן ב-2026-12-16:**
  - הקוד המקורי של Tencent קורא ל-`timestep_embedding(t, 256, self.time_factor)`, ולכן הערך 1000 נכנס למקום של `max_period`. בסיס התדרים הוא 1000 ולא 10000, והמשקלים אומנו כך.
  - התיקון: `hn_model.TIME_MAX_PERIOD = 1000`, `time_embedding.max_period` ב-`hn_config.json`, והאפליקציה קוראת את השדה הזה (`SgEngine`, ברירת מחדל 10000 בשביל TripoSG).
  - איך נמצא: `convert/hn_official_check.py` (`hunyuan-official-check.yml`) השווה מול הקוד המקורי. כל החלקים יצאו זהים חוץ מה-denoiser (cosine 0.986). אחר כך `convert/hn_layer_check.py` (`hunyuan-layer-check.yml`) השווה בלוק אחרי בלוק, ורק ה-time embedding יצא שונה (cosine 0.16).
  - התוצאה: רשת הייחוס על המעבד (30 צעדים) מוציאה דינוזאור נקי שתואם לתמונה. התמונה נמצאת ב-`/mnt/project-files/sculpzy-lab/hunyuan-reference-after-fix.png` בתיקיית הפרויקט.
- **בנייה מחדש של חלק מהחלקים:** dispatch של `build-hunyuan-mini.yml` עם `parts`, למשל `["config,vae","dit0"]`, ועם `reference_steps` (0 מדלג על רשת הייחוס). שתי וריאנטות נוספות נתמכות: `-fast` (`hunyuan-mini-fast-v1`) ו-`-turbo` (`hunyuan-mini-turbo-v1`).

## 5. Stable Fast 3D

- **קוד:** הייצוא ב-`convert/export_sf3d.py`, ה-workflow הוא `build-sf3d.yml`, וה-release יהיה `sf3d-v1`.
- **בלי `HF_TOKEN`** רץ רק smoke test (`smoke_test: true`, משקלים אקראיים, בלי release).
- **מה צריך מהמשתמש:**
  - לאשר את הרישיון של `stabilityai/stable-fast-3d` ב-Hugging Face.
  - להוסיף בריפו Makeo3D סוד בשם `HF_TOKEN` (Settings › Secrets and variables › Actions).
  - **לעולם לא לבקש את הטוקן בצ'אט.**
- **מצב ב-2026-12-16 22:51Z:** המשתמש הוסיף `HF_TOKEN`. ריצה 49918122028 הצליחה עם המשקלים האמיתיים: כל השרשרת ב-ONNX מול הקוד הרשמי בהפרש יחסי 2.3e-06, וכל 12 הגרפים הודרו ל-SM8750 (`sf3d_npu_report.txt` ב-release). `sf3d-v1` נמצא בריפו הפרטי, ונוסף ל-`public_packs.txt`. ההעתקה לציבורי (ריצה 49925312660) לא התחילה בגלל חיוב ב-GitHub (סעיף 9). באפליקציה ההורדה היא בערך 2.3 GB. עוד לא רץ בטלפון.
- **אחרי זה:** מריצים את `build-sf3d.yml`, מוסיפים `sf3d-v1` ל-`.github/qa/public_packs.txt`, ודוחפים. ההעתקה לציבורי רצה מעצמה. בלי בנייה חדשה של האפליקציה, המשבצת של SF3D תציג את כפתור ההורדה במקום ההערה.

## 6. האפליקציה: איפה מה

- **`Services.kt` › `Generator`:**
  - יש בו TRIPOSR, TRIPOSG, HUNYUAN_MINI ו-SF3D.
  - `inThisApp` מסתיר ב-Lab את TripoSR ואת TripoSG.
  - `unavailableReason()` מחזיר את הסיבה שהטלפון לא יכול להריץ מודל (אין NPU, או אזור שהרישיון לא מכסה).
  - `Settings.generator()` ב-Lab חוזר למודל מותקן מהרשימה, או ל-Hunyuan.
- **`ui/EnginePicker.kt`:** משבצת לכל מודל, עם גודל, הורדה, מחיקה ורישיון. כשהמשקלים לא פורסמו בכלל מופיעה הערה בכתום: "עוד לא השגנו את המשקלים של המודל הזה…". כשהטלפון לא מתאים מופיעה הסיבה.
- **`ui/Home.kt` › `LabModelsCard`:** במסך הבית של Lab יש כרטיס "המודלים" שמוביל למסך המודלים ואומר איזה מודל בשימוש.
- **`ui/HubScreens.kt` › `ModelsScreen`:** ב-Lab אין את ההמלצה, את חלקי TripoSR ו-TripoSG ואת בדיקת המעבדים. בדיקת המעבדים מריצה את הגרפים של TripoSR, וכל מודל ב-Lab בודק NPU בעצמו כשהוא רץ.
- **מדידה:** כל ריצה נרשמת ב-`Engines.record()`: המנוע, המעבד שרץ בפועל, הזמן של כל שלב ומספר המשולשים. הרישום מופיע בדוח המלא ובמסך הבדיקות, תחת "השוואת מודלים".
- **הסרת רקע:** u2netp נמצא בתוך ה-APK, ולכן Hunyuan לא צריך את חבילת TripoSR.
- **אמולטור:** ה-AAR של QNN בנוי ל-arm64 בלבד, ולכן אף מנוע לא רץ באמולטור x86_64 של ה-CI. הבדיקות שם הן של הממשק והיציבות, לא של מהירות.

## 7. CI ו-workflows

| workflow | מה הוא עושה | קלטים |
|---|---|---|
| `build-apk.yml` | נבנה בכל push ומפרסם `apk-N` ב-makeo3d-public | – |
| `stress-test.yml` | אמולטור: פרויקטים ו-monkey, ועם `models` גם ריצה לכל מנוע | `models` (למשל `hunyuan_mini,sf3d`), או `[stress:...]` בהודעת הקומיט |
| `ui-screenshots.yml` | צילומי מסכים לענף `ui-screenshots` | – |
| `crafts-qa.yml` | בדיקת מוצרי ההדפסה | – |
| `build-hunyuan-mini.yml` | חבילת Hunyuan | `variant`, `quantize`, `vae`, `reference_steps`, `parts` |
| `build-sf3d.yml` | חבילת SF3D | `smoke_test` |
| `hunyuan-official-check.yml`, `hunyuan-layer-check.yml` | השוואה מול הקוד המקורי של Tencent | – |
| `publish-packs-public.yml` | מעתיק releases לציבורי לפי `.github/qa/public_packs.txt` | `tag`. שורה `<tag> <prefix>,<prefix>` מעתיקה מחדש קבצים בגודל זהה |

**לקחים מהסביבה:**
- `gh` עובד רק דרך `gh api` (REST). GraphQL ו-`gh pr`/`gh run` חסומים. dispatch עובד עם `gh api -X POST .../actions/workflows/<file>/dispatches`. נכס של release מורידים עם `-H "Accept: application/octet-stream" repos/.../releases/assets/<id>`.
- מכסת ה-artifacts של החשבון מלאה, ולכן workflows לא יכולים להעלות artifacts. תוצאות הולכות לענפים או ל-releases.
- מהסשן הזה אין גישה ל-huggingface.co ול-download.pytorch.org, ולכן אין torch מקומי. כל ההמרות רצות ב-CI.
- swap גדול מדי על /mnt ממלא את הדיסק ב-runner. קודם מפנים מקום, ואחר כך מחשבים את גודל ה-swap.
- הורדת תמונות כיול מה-contents API של GitHub נכשלה פעם אחת (dit0). הרצה חוזרת פתרה את זה.
- `stress.sh` מסיים תמיד עם קוד 0, ולכן "success" של ה-workflow לא אומר שהבדיקה עברה. התשובה נמצאת בשורה `RESULT:` בלוג או ב-`summary.txt`.
- בענף הזה, ב-monkey באמולטור, יש ANR בחלק מהסבבים. ה-main thread מחכה ל-RenderThread (`HardwareRenderer.setStopped`) כשהאפליקציה יוצאת לרקע. כך היה כבר ב-apk-122 (סבב אחד ב-a7d93ae, חמישה ב-68f3014, באותו קוד אפליקציה). בענף הראשי זה לא קורה. הסיבה עוד לא נמצאה.

## 8. בניות וקישורים

| בנייה | מה בה |
|---|---|
| apk-119 | החלפת מודל ומריץ השרשרת של SF3D |
| apk-121 | אפליקציה נפרדת, Sculpzy Lab |
| apk-122 | Hunyuan עם תיקון ה-time embedding. עדיין כולל את TripoSR ו-TripoSG |
| apk-123 | המעבר לאפליקציה עם המודלים המתחרים בלבד (גרסת ביניים) |
| apk-124 | **רק המודלים המתחרים**: משבצת לכל מודל, והערה כשאין משקלים. מסך הבית מוביל למודלים. כל הבדיקות עברו, כולל בדיקת העומס. |
| (ed0b0ab) | **Clayra**: מזהה, חתימה, שם ואייקון משלה. לא נבנתה במאגר הזה: GitHub לא התחיל אף ריצה (חיוב) |
| clayra-125 | **Clayra**, נבנתה במאגר הציבורי `israel0548502744-blip/clayra` (ריצה 49932694848, הצליחה). נבדק בבנייה: `com.clayra.app`, השם Clayra, versionCode 125, חתימה SHA-256 79cb59b5…. לא נבדקה בטלפון ולא עברה בדיקת עומס |
| clayra-126/127 | חבילת SF3D מתפרסמת גם מהמאגר clayra: `Pack.repos` מנסה קודם את makeo3d-public ואחר כך את clayra (`ModelStore.release`). ב-127 גם "Powered by Stability AI" בשורת הרישיון של SF3D, והוסרה ההערה הישנה על Hugging Face |
| clayra-128 | רישיונות: קובץ רישיונות מלא, סעיף 6 בתנאי השימוש, TERMS_VERSION 5, שורה בחלון ההסכמה (ראה סעיף 2) |
| clayra-129 | **מראה כתום** ל-Clayra בלבד (`C.lab` ב-`ui/Theme.kt`, רקע, מסך הבית, צבע הרקע והרשת בצופה התלת־ממד, `github/res/values/colors.xml`). הורדה שהסתיימה כשמסך המודלים סגור מסומנת מוכנה (`ModelStore.settled`). בדיקת ההדפסה מתחילה אחרי 1.2 שניות. נבדק בבנייה: `com.clayra.app`, versionCode 129, חתימה 79cb59b5…, התנאים והרישיונות בתוך ה-APK |
| clayra-130 | **כפתור לכל מודל במסך היצירה** (Clayra בלבד): אחרי העלאת תמונה מופיע "צור עם …" לכל מודל שהורד, ולחיצה מתחילה מיד עם אותו מודל (`AppState.start(..., model = g)`). אין יותר בחירת מודל נפרדת במסך הזה. לפני מודל דיפוזיה (Hunyuan) נסגר המודל הפתוח הקודם (`closeOtherEngine` ב-`modelEngine`), כדי שרק מודל אחד יהיה בזיכרון. לא נבדק בטלפון |
| clayra-131 | **Stable Fast 3D נעמד על הבסיס** (`Upright.kt`, נקרא מ-`AppState` רק כש-`generator == SF3D`): מחפש כיוון בטווח 45° מלמטה שבו יש הכי הרבה שטח פנים שטוח שנוגע במישור התמיכה, ומסובב אם הבסיס ≥ 3% מהשטח וההטיה בין 2° ל-40°. בספל הבדיקה: 25.7° ← 0°, 139 ms ב-JVM. כרטיס הפרטים מציין איזה מודל יצר (LAB בלבד). לא נבדק בטלפון |
| clayra-132 | **צפייה: אין קפיצה כשמרימים אצבעות אחרי הזזה בשתי אצבעות** (`MeshView.onTouchEvent`). שתי סיבות: ב-`ACTION_POINTER_UP` המרכז חושב גם עם האצבע שמורמת, אז נקודת העוגן הייתה שגויה; ואחרי שנשארה אצבע אחת היא סובבה את המודל. עכשיו המרכז נמדד בלי `e.actionIndex`, והדגל `twoFingers` (נדלק ב-`POINTER_DOWN`, נכבה ב-`ACTION_DOWN`) עוצר סיבוב עד שכל האצבעות מורמות. אותו קוד בדיוק קיים ב-Sculpzy. לא נבדק בטלפון |
| clayra-133 | כרטיס "המודלים" במסך הבית: הוסרה השורה "יוצר עם … לחץ כדי להחליף", כי המודל נבחר עכשיו במסך היצירה. השורה נשארת רק כשלא הורד אף מודל (`LabModelsCard` ב-`ui/Home.kt`). |
| clayra-134 | לפי בקשת המשתמש: מסך היצירה חזר לכרטיסי מודל זה לצד זה וכפתור יצירה אחד (בוטל הכפתור-לכל-מודל של 130); אין בחירת מעבד ב-Clayra (המודלים רצים רק על ה-NPU, ה-encoder של SF3D הוא רק גרפים ל-NPU) ו-start מקבל choice=null. כרטיס המודלים במסך הבית מופיע רק כשאין מודל מורד. תווית "רץ על CPU" הייתה שגויה: כשהמנוע נשאר פתוח מהריצה הקודמת `TripoEngine.load` חזר בלי `onAttempt`, והמסך נשאר עם הניחוש הראשון (`Capabilities.best`, שב-Clayra תמיד CPU כי בדיקת המעבדים מריצה גרפים של TripoSR). עכשיו `load` מדווח `encoderBackend` גם כשהוא חוזר מוקדם, והניחוש הראשון ב-LAB הוא NPU. אותו `load` משותף עם Sculpzy. |

**ריצה ראשונה בטלפון (2026-12-17 02:05, בנייה 127, S25 Ultra):** Hunyuan3D-2mini על ה-NPU, 68.0 שניות: ENCODE 9.4, DENOISE 33.8 (30 צעדים), FIELD 19.6, SURFACE 1.7, COLOR 1.5, TEXTURE 1.9. 573,448 משולשים, אטום, דופן מינימלית 2.66 מ"מ. בדיקת עומס (2 פרויקטים × 3 סבבים) עברה בלי קריסה, אבל ה-heap הגיע ל-510 מתוך 512 MB בזמן פתיחת המודל הצפוף בזמן שבדיקת ההדפסה הקודמת עוד רצה.

קישור להורדה: `https://github.com/israel0548502744-blip/makeo3d-public/releases/download/apk-N/Makeo3D.apk`

## 9. צעדים פתוחים

1. **בדיקה בטלפון (המשתמש):** להתקין את הבנייה האחרונה, להוריד את Hunyuan במסך המודלים, ליצור מאותה תמונה, ולשלוח את הזמן וצילום מסך. הזמן מופיע גם בדוח.
2. **השוואת מהירות מול TripoSR ו-TripoSG:** ב-Lab הם כבר לא נמצאים, ולכן משווים בין שתי האפליקציות. יוצרים מאותה תמונה ב-Sculpzy הרגילה (TripoSR ו-TripoSG) וב-Sculpzy Lab (Hunyuan), ומשווים את השורות של `Engines.record` בדוח של כל אחת, כולל המעבד שרץ בפועל.
3. **Clayra-125 בטלפון (המשתמש):** להתקין מהמאגר clayra ולבדוק שם, אייקון והורדת Hunyuan.
4. **חיוב ב-GitHub (המשתמש):** מ-2026-12-16 22:43Z אף job חדש לא מתחיל ("recent account payments have failed or your spending limit needs to be increased"). אחרי שהמשתמש מתקן: `rerun-failed-jobs` לריצות 49923903231 (APK), 49923902833 (עומס), 49923902700 (צילומי מסך), 49923902983 (הדפסה), 49925312660 (העתקת SF3D לציבורי).
5. **SF3D:** אחרי ההעתקה לבדוק בטלפון (סעיף 5).
6. **רישיונות לפני מכירה:** הקבצים והתנאים כבר באפליקציה (סעיף 2). חסרים: השם המשפטי המלא של הספק בתנאים, הרשמה ב-Stability לפני שימוש מסחרי ב-SF3D, והחלפת ISNet באפליקציה למכירה.

## 10. איך עובדים עם המשתמש

- **עונים תמיד בעברית**, קצר וברור.
- **לא אומרים שמשהו עובד בלי בדיקה אמיתית:** ריצת CI, צילום מסך או דיווח מהטלפון.
- **סודות** נכנסים רק ל-GitHub Secrets, ולעולם לא מבקשים אותם בצ'אט.
- **לא מריצים סוכנים במקביל** אלא אם המשתמש ביקש.
- **ElevenLabs ו-vidIQ:** שואלים לפני שימוש.
- **אחרי כל שינוי באפליקציה:** מחכים ל-CI ושולחים קישור ל-APK.
- **אין שמות של מודלים בהודעות קומיט.**
- **המשתמש רוצה סשן אחד שיודע הכל.** הקובץ הזה הוא הבסיס של אותו סשן, ולכן מעדכנים אותו אחרי כל אבן דרך.


## Stable Fast 3D: האם האיכות היא תקלה אצלנו? (17.12)

הרצתי את שרשרת ה-ONNX המקורית של SF3D ב-fp32 על המעבד, על אותה תמונת ספל (צולמה בערך 25° מלמעלה), עם חילוץ באותה רשת 192 כמו באפליקציה: 33,424 קודקודים ו-66,848 משולשים, כמעט זהה לטלפון (34K/68K). גם במקור הספל מוטה, הפה סגור (אין חלל) והדפנות גליות. ערך השדה בתוך הספל 2.4–3.1 מול סף 2.30; העלאת הסף רק אוכלת את הצורה והפקק נשאר, כלומר החלל מלא בשדה של המודל עצמו.

מסקנה: לא תקלה בהעברה ל-NPU ולא בחילוץ. אלה מגבלות של SF3D: הוא בונה את העצם במסגרת המצלמה בהנחה שהצילום ישר (לכן הטיה בצילום מלמעלה), ממלא חללים שהוא לא רואה, והטריפליין שלו משאיר גלים. Hunyuan הוא מודל דיפוזיה שמייצר את כל הצורה, ולכן הספל שלו חלול וישר. ל-TripoSR ב-Sculpzy אין כאן תיקון בקוד המשותף; TripoSR מניח גם הוא מצלמה ישרה, אז `Upright.stand` עשוי לעזור גם לו. תמונות ההשוואה: /mnt/project-files/sculpzy-lab/sf3d-check/.
