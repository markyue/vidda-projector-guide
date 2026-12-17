plugins { id("com.android.application") }

android {
    buildTypes.named("release") { vcsInfo.include = false }
    namespace = "tv.c3s.guide.home"
    compileSdk = 34
    defaultConfig {
        applicationId = "tv.c3s.guide.home"
        minSdk = 34
        targetSdk = 34
        versionCode = 10305
        versionName = "1.3.5"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main").java.srcDir("../shared")
    sourceSets.getByName("main").assets.srcDir("../shared-assets")
    sourceSets.getByName("test").java.srcDir("checks")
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
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
