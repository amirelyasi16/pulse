# پالس: ساخت APK امضاشده برای مایکت

## یک‌بار تنظیم (برای نسخه‌ی امضاشده)
در GitHub: Settings ← Secrets and variables ← Actions ← New repository secret، دو مورد بسازید:
- `KEYSTORE_BASE64` : کل متن فایل keystore_base64.txt
- `KEYSTORE_PASSWORD` : متن فایل password.txt
(فایل‌ها در بسته‌ی pulse-keystore هستند. آن بسته را هرگز در GitHub آپلود نکنید.)

## ساخت
تب Actions ← Build APK ← Run workflow. بعد از تیک سبز در Artifacts:
- `Pulse-release-signed` ← فایل آماده‌ی انتشار در مایکت
- `Pulse-debug` ← فقط برای تست

## نام پکیج
در `capacitor.config.json` مقدار `appId` (فقط حروف انگلیسی). قبل از اولین انتشار به نام یکتای خودتان عوض کنید و بعد از انتشار دیگر عوض نکنید.

## آپدیت
در `version.json` عدد `code` را برای هر نسخه‌ی جدید یکی بالا ببرید.
