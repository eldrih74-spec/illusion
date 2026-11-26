# Иллюзия: пакет иконок для Android

Пара: иконка «Отражение» и надпись «Отражение».
Палитра: #0E1E33 (фон), #EAF2FF (знак), #6FB7FF (отражение).

## Как подключить
1. Скопируйте папку `app/src/main/res` в свой проект с объединением папок.
   Файлы с теми же именами (ic_launcher*) замените.
2. Проверьте, что в `AndroidManifest.xml` указано:
       android:icon="@mipmap/ic_launcher"
       android:roundIcon="@mipmap/ic_launcher_round"
3. Сплэш-экран:
   - добавьте зависимость `implementation("androidx.core:core-splashscreen:1.0.1")`;
   - в `values/illusion_splash.xml` и `values-v31/illusion_splash.xml` замените
     `@style/Theme.Illusion` на имя основной темы приложения;
   - назначьте `android:theme="@style/Theme.Illusion.Starting"` для `<activity>`,
     которая запускается первой;
   - в `onCreate()` до `super.onCreate()` вызовите `installSplashScreen()`.
   Анимация иконки и надпись внизу экрана работают только на Android 12+ (ограничение системы).
   На Android 6–11 показывается статичная иконка `splash_icon.xml`.
4. Анимация сплэш-экрана (Android 12+): `drawable/splash_icon_animated.xml`, 1000 мс.
   Подключена в `values-v31/illusion_splash.xml`, отдельно настраивать ничего не нужно.
   Плавный уход сплэш-экрана (по желанию): `code_samples/MainActivity_splash.kt`.

## Состав
app/src/main/res/
  mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml   адаптивная иконка (фон, передний и монохромный слои)
  drawable/ic_launcher_foreground.xml   передний слой, вектор 108 dp
  drawable/ic_launcher_background.xml   фоновый слой
  drawable/ic_launcher_monochrome.xml   тематическая иконка Android 13+
  drawable/splash_icon.xml              иконка сплэш-экрана, 288 dp (Android 6–11)
  drawable/splash_icon_animated.xml     анимированная иконка сплэш-экрана (Android 12+)
  drawable/splash_branding.xml          надпись для сплэш-экрана, 200×80 dp
  mipmap-mdpi … xxxhdpi/                PNG 48/72/96/144/192 px, квадрат и круг (Android 7 и ниже)
  values/illusion_colors.xml            цвета бренда
  values/, values-v31/illusion_splash.xml  темы сплэш-экрана
app/src/main/ic_launcher-playstore.png  512×512
play_store/icon_512.png                 иконка для Google Play Console
play_store/feature_graphic_1024x500.png баннер для Google Play
source_svg/                             исходники в SVG, все буквы в кривых

## Технические детали
- Знак помещается в безопасную зону 66 dp, поэтому любая маска лаунчера его не обрежет.
- Отражение сделано градиентом в VectorDrawable (поддерживается с API 24; адаптивные иконки работают с API 26).
- Надпись нарисована линиями в том же стиле, что и знак, без системных шрифтов.
