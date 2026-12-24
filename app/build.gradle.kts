import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "ma.warsh.mushaf"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    defaultConfig {
        applicationId = "ma.warsh.mushaf"
        minSdk = 24
        targetSdk = 36
        // كل بناء كيفوت بيه رقم جديد، باش يبان من شاشة «الإصدار» أشمن نسخة مثبّتة على الهاتف.
        versionCode = 73
        versionName = "1.52.23-beyond"
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.exists()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        // نسخة تجربة مستقلة: applicationId مختلف باش تتركب حدا النسخة العادية بلا ما تمسها،
        // و موقعة بمفتاح الـ debug ديال أندرويد.
        // اللاحقة كتتطبق غير ملي كنبنيها بيدينا بـ -PseparateDebug؛ بلاها (و هادا اللي كيديرو
        // الـ CI) الـ applicationId كيبقى ma.warsh.mushaf باش المحاكي يلقى التطبيق.
        debug {
            if (project.hasProperty("separateDebug")) {
                applicationIdSuffix = ".debug"
                versionNameSuffix = "-debug"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
}

dependencies {
    // Compose: نفس مكتبات التطبيق السابق، بنسخة متوافقة مع Kotlin 2.0.21 المستعملة هنا.
    implementation(platform("androidx.compose:compose-bom:2026.02.00"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
}
