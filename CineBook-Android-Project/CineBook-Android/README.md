# CineBook Android app

Ye Android Studio ka project hai. Isme CineBook website ek app ke andar chalti hai.
App ko kuch alag se install ya setup nahi karna padta. Website ki files `app/src/main/assets` mein hain.

## APK banane ke steps (ek baar)

1. **Android Studio** install karo (developer.android.com/studio). Ye JDK saath le aata hai.
2. Android Studio mein **Open** dabao aur ye poora `CineBook-Android` folder chuno.
3. Neeche "Gradle sync" ka kaam khatam hone tak ruko. Pehli baar kuch minute lagte hain aur internet chahiye.
4. Menu mein **Build > Build Bundle(s) / APK(s) > Build APK(s)** dabao.
5. Kaam hone par neeche "APK(s) generated" dikhega. **locate** dabao. File yahan milti hai:
   `app/build/outputs/apk/debug/app-debug.apk`
6. Is APK ko phone mein bhejo aur install karo (phone mein "Install unknown apps" allow karna padega).

Phone mein Android 10 ya naya hona chahiye.

Command line se: `./gradlew assembleDebug` (Windows par `gradlew.bat assembleDebug`).

## Play Store ya sabko dene ke liye

Android Studio mein **Build > Generate Signed Bundle / APK** chuno aur apni signing key banao.
Wo key kho di to app update nahi ho payega, isliye use kahin surakshit rakho.

## Website badalne par app kaise update kare

1. Naya `index.html` (aur `libs/jspdf.umd.min.js`) `app/src/main/assets` mein copy karo, purani file par replace karke.
2. APK dobara banao.

**Ya hamesha latest site dikhane ke liye:** `MainActivity.java` mein `SITE_URL` mein apni Netlify site ka address likh do
(jaise `"https://your-site.netlify.app/"`). Tab app khulte hi hosted site dikhayegi, aur APK dobara banane ki zaroorat nahi.
Is mode mein internet zaroori hai.

## Kya kya kaam karta hai

- PDF ticket, GST invoice aur calendar file **Downloads/CineBook** folder mein save hoti hain aur turant khul jaati hain.
- Back button: pehle khula hua window band hota hai, phir "Press back again to exit".
- Admin ke poster upload ke liye phone ki gallery khulti hai.
- Entry check ka QR scanner phone ke camera se chalta hai (pehli baar camera ki permission poochhta hai).
- Trailer full screen mein chalta hai.
- App sirf apni site aur Supabase se baat karti hai. Doosre links phone ke browser mein khulte hain.

## Zaroori jankari

- App ID: `com.cinebook.app`. Naam badalna ho to `app/src/main/res/values/strings.xml` dekho.
- Supabase mein koi badlav nahi chahiye. Pehle wale SQL files hi kaafi hain.
