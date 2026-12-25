plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.angle084.weatherbridge"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.angle084.weatherbridge"
        minSdk = 33
        targetSdk = 36
        versionCode = 5
        versionName = "0.3.1"
    }
    ndkVersion = "28.2.13676358"
    defaultConfig.ndk.abiFilters += "arm64-v8a"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    bundle.language.enableSplit = false
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    packaging.resources.merges += "META-INF/xposed/*"
}

// Include the exact license and notice from the tagged source in every APK.
abstract class BundleNotices : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val notices: ConfigurableFileCollection
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction fun bundle() {
        val dir = destination.dir("licenses").get().asFile
        dir.mkdirs()
        notices.forEach { it.copyTo(dir.resolve(it.name), overwrite = true) }
    }
}

androidComponents.onVariants { variant ->
    val bundleNotices = tasks.register<BundleNotices>("bundle${variant.name.replaceFirstChar { it.uppercase() }}Notices") {
        notices.from(rootProject.file("LICENSE"), rootProject.file("NOTICE"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(bundleNotices, BundleNotices::destination)
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    val miuix = "0.9.5-rc06"
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuix")
    testImplementation("junit:junit:4.13.2")
}
