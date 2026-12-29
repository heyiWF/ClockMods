import java.security.KeyFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Only explicit direct builds compile the signer or read any credentials.
val directWeather = providers.gradleProperty("qweather.direct").orNull == "true"
val weatherSource = if (directWeather) "direct" else "proxy"
val qweatherProperties = Properties()
val qweatherFile = rootProject.file(providers.gradleProperty("qweather.file").getOrElse("qweather.properties"))
if (directWeather && qweatherFile.isFile) {
    qweatherFile.inputStream().use(qweatherProperties::load)
    // Only opt-in builds read the signing key. No token is minted at build time.
    val keyFile = qweatherProperties.getProperty("privateKeyFile", "").trim()
    val raw = if (keyFile.isNotEmpty()) qweatherFile.parentFile.resolve(keyFile).readText()
              else qweatherProperties.getProperty("privateKeyBase64", "")
    if (keyFile.isNotEmpty() || (raw.isNotBlank() && !raw.startsWith("replace-"))) {
        val encoded = raw.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
            .filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
        val key = Base64.getDecoder().decode(encoded)
        KeyFactory.getInstance("Ed25519").generatePrivate(PKCS8EncodedKeySpec(key))
        qweatherProperties.setProperty("privateKeyBase64", Base64.getEncoder().encodeToString(key))
    }
}

fun qweatherValue(key: String, fallback: String): String =
    qweatherProperties.getProperty(key, fallback)
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

android {
    sourceSets.getByName("main").java.directories.add("src/$weatherSource/java")
    sourceSets.getByName("test").java.directories.add("src/$weatherSource-test/java")
    if (directWeather) {
        sourceSets.getByName("main").kotlin.directories.add("src/direct/kotlin")
        sourceSets.getByName("test").kotlin.directories.add("src/direct-test/kotlin")
    }

    namespace = "com.clockmods"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    buildFeatures {
        buildConfig = true
        compose = true
        resValues = true
    }

    val themeOrigin = providers.gradleProperty("themes.baseUrl").getOrElse("")
    require(themeOrigin.isEmpty() || Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._-]+)*").matches(themeOrigin)) {
        "themes.baseUrl must be an HTTPS base URL without a trailing slash"
    }
    defaultConfig {
        buildConfigField("String", "THEME_ORIGIN", "\"$themeOrigin\"")
        applicationId = providers.gradleProperty("clockmods.auditApplicationId").getOrElse("com.clockmods")
        minSdk = 31
        targetSdk = 37
        testInstrumentationRunner = providers.gradleProperty("clockmods.testRunner").getOrElse("com.clockmods.widget.WidgetAcceptanceInstrumentation")
        versionCode = 1
        versionName = "1.0"

        if (directWeather) {
            buildConfigField("String", "QWEATHER_API_HOST", "\"${qweatherValue("apiHost", "")}\"")
            buildConfigField("String", "QWEATHER_CREDENTIAL_ID", "\"${qweatherValue("credentialId", "")}\"")
            buildConfigField("String", "QWEATHER_DEVELOPER_ID", "\"${qweatherValue("developerId", "")}\"")
            buildConfigField("String", "QWEATHER_PROJECT_ID", "\"${qweatherValue("projectId", "")}\"")
            buildConfigField("String", "QWEATHER_PRIVATE_KEY_BASE64", "\"${qweatherValue("privateKeyBase64", "")}\"")
        }
    }

    flavorDimensions += "experience"
    productFlavors {
        create("ultimate") {
            dimension = "experience"
            applicationIdSuffix = ".ultimate"
            versionNameSuffix = "-ultimate"
            resValue("string", "app_name", "ClockMods Ultimate")
            // Keep the installed launcher component stable across the View-to-Compose upgrade.
            manifestPlaceholders["launcherActivity"] = ".ultimate.UltimateMainActivity"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("net.sf.biweekly:biweekly:0.6.8") {
        exclude(group = "com.fasterxml.jackson.core", module = "jackson-core")
    }
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Share the Material loading indicator and its supported AndroidX versions with Ultimate Views.
    implementation("com.google.android.material:material:1.14.0")
    constraints {
        implementation("androidx.appcompat:appcompat:1.7.1")
        implementation("androidx.viewpager2:viewpager2:1.1.0")
    }
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    implementation("androidx.recyclerview:recyclerview:1.3.1")
    implementation("androidx.work:work-runtime:2.11.2")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("cn.6tail:tyme4j:1.5.1")
    if (directWeather) implementation("net.i2p.crypto:eddsa:0.3.0")
    implementation("org.apache.commons:commons-csv:1.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("commons-codec:commons-codec:1.17.1")
}
