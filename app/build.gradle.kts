// Plik: build.gradle (moduł aplikacji)

plugins {
    id("com.android.application")
}

// Sekcja configurations.all {} dodana, aby wykluczyć zbędne moduły Kotlin JDK 
// i zapobiec błędom duplikacji klas Kotlin.
configurations.all {
    resolutionStrategy {
        // Użycie mapOf, nazwanych argumentów i jawnych typów
        exclude(mapOf("group" to "org.jetbrains.kotlin", "module" to "kotlin-stdlib-jdk7"))
        exclude(mapOf("group" to "org.jetbrains.kotlin", "module" to "kotlin-stdlib-jdk8"))
    }
}


android {
    namespace = "com.example.supportcallapp"
    compileSdk = 36


    defaultConfig {
        applicationId = "com.example.supportcallapp"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    packagingOptions {
        resources {
            // Dodano, aby uniknąć błędów duplikacji plików .so (bibliotek natywnych)
            pickFirsts.add("**/*.so")
        }
    }


}

repositories {
    google()
    mavenCentral()
    flatDir {
        // Definicja folderu, w którym znajdują się lokalne pliki .aar
        dirs("libs")
    }
}

dependencies {
    // 💥 POPRAWKA: Usunięto duplikat! Pozostawiono tylko tę deklarację, 
    // która korzysta z repozytorium flatDir.
    implementation(":linphone-sdk-android-5.4.62@aar")

    // Standardowe zależności AndroidX
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.9.0")
    implementation("androidx.activity:activity:1.7.2")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // Zależności testowe
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}