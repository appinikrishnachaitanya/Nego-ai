plugins {
    id("com.android.application") version "8.7.2" apply false
    // Bumped to match the kotlin-stdlib version firebase-ai-ondevice's
    // transitive mlkit genai-schema dependency actually resolves to —
    // confirmed by a real build failure in this environment, not a guess.
    id("org.jetbrains.kotlin.android") version "2.4.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
}
