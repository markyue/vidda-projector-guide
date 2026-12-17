plugins { id("com.android.application") }

android {
    buildTypes.named("release") { vcsInfo.include = false }
    namespace = "tv.c3s.guide.live"
    compileSdk = 34
    defaultConfig {
        applicationId = "tv.c3s.guide.live"
        minSdk = 26
        targetSdk = 34
        versionCode = 10305
        versionName = "1.3.5"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main").java.srcDir("../../shared")
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro")
        }
    }
    packaging { resources.excludes.addAll(listOf("META-INF/*.kotlin_module")) }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "1400m"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("suiteRoot", rootProject.projectDir.absolutePath)
                if (System.getProperty("shots") != null) it.systemProperty("shots",System.getProperty("shots"))
            }
        }
    }
}
configurations.configureEach {
    exclude(group = "androidx.profileinstaller", module = "profileinstaller")
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.annotation:annotation-experimental:1.4.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
}
