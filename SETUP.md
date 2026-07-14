# English Companion — Setup Instructions

## Files to paste (in this order):

### 1. app/build.gradle.kts
Replace EVERYTHING in the existing file.

### 2. app/src/main/AndroidManifest.xml
Replace EVERYTHING in the existing file.

### 3. app/src/main/res/values/themes.xml
Replace EVERYTHING in the existing file.

### 4. app/src/main/res/values/strings.xml
Replace EVERYTHING (or just check app_name is "English Companion").

### 5. app/src/main/java/com/topistudios/englishcompanion/MainActivity.kt
Replace EVERYTHING in the existing file.

## After pasting all files:
1. Click "Sync Now" when the banner appears in Android Studio
2. Connect your Android phone via USB (enable USB Debugging in Developer Options)
3. Press the green ▶ Run button

## API Key:
Make sure local.properties has:
GROQ_API_KEY=your_key_here
