plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "id.my.f1zz.tones"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        minSdk = 33
        targetSdk = 36
    }
    flavorDimensions += "source"
    productFlavors {
        create("media") {
            dimension = "source"
            applicationId = "id.my.f1zz.tones.media"
            resValue("string", "app_name", "YAAMA • 440 Hz")
        }
        create("game") {
            dimension = "source"
            applicationId = "id.my.f1zz.tones.game"
            resValue("string", "app_name", "YAAMA • 880 Hz")
        }
    }
    buildFeatures { resValues = true }
}
