# مصحف ورش — تطبيق أندرويد (Kotlin)

تطبيق يعرض مصحف ورش عن نافع (نسخة تطبيق وحي، مصحف المدينة ١٤٢٨) بالخطوط نفسها:
604 صفحات، كل صفحة بخطها الخاص (p1.ttf … p604.ttf) وبأسطرها كما هي في وحي.

## البنية

```
app/src/main/assets/pages.json    أسطر الصفحات (رموز الخطوط بترتيب بصري من اليمين)
app/src/main/assets/surahs.json   فهرس السور: الاسم، أول صفحة، عدد الآيات
app/src/main/assets/fonts/        p1.ttf … p604.ttf + bsml.ttf (خط البسملة)
```

## الشيفرة

- `MushafPageView.kt`: يرسم صفحة على Canvas: يختار حجم الخط اللي كيدخل فيه أطول سطر،
  يرسم كل سطر محاذى لليمين، والبسملة بالرمز الخاص بها فـ bsml.ttf، ورقم الصفحة بالأرقام العربية.
- `MushafRepository.kt`: قراءة pages.json / surahs.json وتحميل الخطوط (Typeface) مع تخزين مؤقت.
- `MainActivity.kt`: ViewPager2 باتجاه RTL، فهرس السور، الانتقال إلى صفحة، وحفظ آخر صفحة.

## البناء

افتح المجلد `WarshMushaf` في Android Studio (Ladybug أو أحدث) واضغط Run،
أو من الطرفية إذا كان Gradle مثبتا:

```
gradle assembleDebug
```

ملف APK يخرج في `app/build/outputs/apk/debug/app-debug.apk`.
minSdk 24 (Android 7.0)، Kotlin 2.0، Material 3.
